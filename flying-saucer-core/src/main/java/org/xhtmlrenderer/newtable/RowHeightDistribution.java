package org.xhtmlrenderer.newtable;

import org.xhtmlrenderer.css.constants.CSSName;
import org.xhtmlrenderer.css.style.CalculatedStyle;
import org.xhtmlrenderer.css.style.CssContext;
import org.xhtmlrenderer.render.Box;

import java.util.List;
import java.util.stream.IntStream;
import java.util.stream.Stream;

/**
 * Decides which rows get the space left in a table which is higher than its rows.
 * CSS 2.1 leaves this undefined, so we do what browsers do:
 * <ol>
 *     <li>Only {@code tbody} sections grow, if there are any.</li>
 *     <li>Rows with a percentage height grow up to that part of their section.</li>
 *     <li>The rest goes to rows with auto height, in proportion to their heights
 *     (or to all rows of the section, if none of them has auto height).</li>
 * </ol>
 */
final class RowHeightDistribution {
    private final List<Section> sections;
    private final boolean lastRowFixed;

    private RowHeightDistribution(List<Section> sections, boolean lastRowFixed) {
        this.sections = sections;
        this.lastRowFixed = lastRowFixed;
    }

    static RowHeightDistribution of(CssContext c, TableBox table) {
        List<TableSectionBox> all = table.getChildren().stream()
                .map(TableSectionBox.class::cast)
                .filter(section -> section.getChildCount() > 0)
                .toList();
        List<TableSectionBox> bodies = all.stream()
                .filter(section -> !section.isHeader() && !section.isFooter())
                .toList();
        List<Section> growing = (bodies.isEmpty() ? all : bodies).stream()
                .map(section -> Section.of(c, section))
                .filter(Section::isFlexible)
                .toList();
        boolean lastRowFixed = !all.isEmpty() && Row.of(c, all.get(all.size() - 1).getLastRow()).fixed();
        return new RowHeightDistribution(growing, lastRowFixed);
    }

    /**
     * @return false if the last row of the table should get all the remaining space
     */
    boolean isNeeded() {
        return !sections.isEmpty() &&
                (lastRowFixed || sections.stream().anyMatch(Section::hasPercentage));
    }

    /**
     * Sets the final heights of rows. Must be called when all the rows are laid out with their natural heights.
     */
    void distribute(int surplus) {
        int[] shares = share(surplus, sections.stream().mapToInt(Section::height).toArray());
        for (int i = 0; i < shares.length; i++) {
            sections.get(i).grow(shares[i]);
        }
    }

    /**
     * Splits the amount in proportion to weights, without losing anything on rounding.
     */
    static int[] share(int amount, int[] weights) {
        long totalWeight = IntStream.of(weights).asLongStream().sum();
        int[] result = new int[weights.length];
        if (totalWeight == 0) {
            return result;
        }
        long weight = 0;
        int shared = 0;
        for (int i = 0; i < weights.length; i++) {
            weight += weights[i];
            int next = (int) (amount * weight / totalWeight);
            result[i] = next - shared;
            shared = next;
        }
        return result;
    }

    private record Section(List<Row> rows) {
        static Section of(CssContext c, TableSectionBox section) {
            return new Section(section.getChildren().stream()
                    .map(row -> Row.of(c, (TableRowBox) row))
                    .toList());
        }

        boolean hasPercentage() {
            return rows.stream().anyMatch(Row::hasPercentage);
        }

        boolean isFlexible() {
            return rows.stream().anyMatch(row -> row.hasPercentage() || row.isAuto());
        }

        /** Includes spacing between the rows */
        int height() {
            TableRowBox first = rows.get(0).box();
            TableRowBox last = rows.get(rows.size() - 1).box();
            return Math.max(1, last.getAbsY() + last.getHeight() - first.getAbsY());
        }

        void grow(int surplus) {
            int[] missing = missingToPercentage(height() + surplus);
            int forPercentages = (int) Math.min(surplus, IntStream.of(missing).asLongStream().sum());
            int[] percentageShares = share(forPercentages, missing);

            boolean hasAuto = rows.stream().anyMatch(Row::isAuto);
            int[] weights = IntStream.range(0, rows.size())
                    .map(i -> !hasAuto || rows.get(i).isAuto() ?
                            Math.max(1, rows.get(i).box().getHeight() + percentageShares[i]) : 0)
                    .toArray();
            int[] restShares = share(surplus - forPercentages, weights);

            for (int i = 0; i < rows.size(); i++) {
                TableRowBox row = rows.get(i).box();
                row.setHeightOverride(row.getHeight() + percentageShares[i] + restShares[i]);
            }
        }

        private int[] missingToPercentage(int sectionHeight) {
            int[] result = new int[rows.size()];
            float available = 100;
            for (int i = 0; i < result.length; i++) {
                float percentage = Math.min(available, rows.get(i).percentage());
                available -= percentage;
                result[i] = Math.max(0, (int) (sectionHeight * percentage / 100) - rows.get(i).box().getHeight());
            }
            return result;
        }
    }

    /**
     * @param percentage the biggest percentage height of the row and its cells; 0 if there is none
     * @param fixed      whether the row or any of its cells has an absolute height
     */
    private record Row(TableRowBox box, float percentage, boolean fixed) {
        static Row of(CssContext c, TableRowBox row) {
            List<CalculatedStyle> styles = Stream.concat(
                    Stream.of(row.getStyle()),
                    row.getChildren().stream().map(Box::getStyle).filter(style -> style.getRowSpan() == 1)
            ).filter(style -> !style.isAutoHeight()).toList();

            float percentage = 0;
            boolean fixed = false;
            for (CalculatedStyle style : styles) {
                if (style.hasAbsoluteUnit(CSSName.HEIGHT)) {
                    fixed |= style.getFloatPropertyProportionalHeight(CSSName.HEIGHT, 0, c) > 0;
                } else {
                    percentage = Math.max(percentage, style.asFloat(CSSName.HEIGHT));
                }
            }
            return new Row(row, percentage, fixed);
        }

        boolean hasPercentage() {
            return percentage > 0;
        }

        boolean isAuto() {
            return !hasPercentage() && !fixed;
        }
    }
}
