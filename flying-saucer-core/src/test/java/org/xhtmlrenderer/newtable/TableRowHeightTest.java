package org.xhtmlrenderer.newtable;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.w3c.dom.Document;
import org.xhtmlrenderer.render.Box;
import org.xhtmlrenderer.resource.XMLResource;
import org.xhtmlrenderer.simple.Graphics2DRenderer;

import java.awt.Dimension;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.StringReader;
import java.util.List;
import java.util.stream.Stream;

import static java.awt.image.BufferedImage.TYPE_INT_ARGB;
import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Timeout.ThreadMode.SEPARATE_THREAD;

/**
 * Which rows get the remaining space of a table which is higher than its rows
 * (<a href="https://github.com/flyingsaucerproject/flyingsaucer/pull/185">#185</a>).
 * Unless stated otherwise, the expected heights are those of Chrome.
 */
class TableRowHeightTest {
    private static final String STYLE = """
            @page { size: 400px 400px; margin: 0; }
            body { margin: 0; font-size: 16px; line-height: 20px; }
            table { border-collapse: collapse; height: 300px; }
            td { padding: 0; }
            """;
    private static final String A = row("a");
    private static final String B = row("b");
    private static final String C = row("c");
    private static final String D = row("d");

    @ParameterizedTest
    @ValueSource(strings = {".b { height: 100% }", ".b td { height: 100% }"})
    void fullHeightRowGetsAllRemainingSpace(String css) {
        assertThat(rowHeights(css, A + B + C)).containsExactly(20, 260, 20);
    }

    @Test
    void percentageIsAPartOfTheTable() {
        assertThat(rowHeights(".b { height: 50% }", A + B + C)).containsExactly(75, 150, 75);
    }

    @Test
    void percentageIncludesSpacingBetweenRows() {
        assertThat(rowHeights("table { border-collapse: separate; border-spacing: 10px } .b { height: 50% }", A + B + C))
                .containsExactly(60, 140, 60);
    }

    @Test
    void percentagesAreLimitedTo100InTotal() {
        assertThat(rowHeights(".a { height: 80% } .b { height: 60% }", A + B + C)).containsExactly(223, 57, 20);
    }

    @Test
    void allRowsGrowIfNoneHasAutoHeight() {
        assertThat(rowHeights(".a { height: 20% } .b { height: 30% }", A + B)).containsExactly(120, 180);
        assertThat(rowHeights(".a { height: 50% } .b { height: 30px }", A + B)).containsExactly(250, 50);
    }

    @Test
    void fixedRowKeepsItsHeightNextToPercentage() {
        assertThat(rowHeights(".a { height: 50% } .b { height: 30px }", A + B + C)).containsExactly(150, 30, 120);
    }

    @ParameterizedTest
    @ValueSource(strings = {".c { height: 30px }", ".c td { height: 30px }"})
    void fixedLastRowKeepsItsHeight(String css) {
        assertThat(rowHeights(css, A + B + C)).containsExactly(135, 135, 30);
    }

    @Test
    void autoRowsGrowInProportionToTheirHeights() {
        assertThat(rowHeights(".c { height: 30px } .b { line-height: 40px }", A + B + C)).containsExactly(90, 180, 30);
    }

    @Test
    void onlyBodyGrows() {
        String rows = "<thead>" + A + "</thead><tbody>" + B + C + "</tbody><tfoot>" + D + "</tfoot>";
        assertThat(rowHeights(".b { height: 50% }", rows)).containsExactly(20, 130, 130, 20);
        assertThat(rowHeights(".b { height: 100% }", rows)).containsExactly(20, 240, 20, 20);
        assertThat(rowHeights(".d { height: 30px }", rows)).containsExactly(20, 125, 125, 30);
    }

    @Test
    void bodiesGrowInProportionToTheirHeights() {
        assertThat(rowHeights(".c { height: 100% }", "<tbody>" + A + B + "</tbody><tbody>" + C + D + "</tbody>"))
                .containsExactly(75, 75, 130, 20);
    }

    @Test
    void rowspan() {
        String rows = "<tr><td rowspan='2'>x</td><td>y</td></tr><tr class='b'><td>z</td></tr>" + C;
        assertThat(rowHeights(".b { height: 100% }", rows)).containsExactly(20, 260, 20);
    }

    /** Unlike Chrome, which would give 100px to each row */
    @Test
    void lastRowGetsRemainingSpaceIfNoRowHasHeight() {
        assertThat(rowHeights("", A + B + C)).containsExactly(20, 20, 260);
    }

    @Test
    void rowsHigherThanTableKeepTheirHeights() {
        assertThat(rowHeights("table { height: 50px } .b { height: 100% }", A + B + C)).containsExactly(20, 20, 20);
    }

    @Test
    void percentageIsIgnoredInTableWithAutoHeight() {
        assertThat(rowHeights("table { height: auto } .b { height: 100% }", A + B + C)).containsExactly(20, 20, 20);
    }

    @Test
    void contentIsAlignedInGrownRow() {
        List<Box> lines = lines(layout(".b { height: 100% } .b td { vertical-align: bottom }", "", A + B + C, false));
        assertThat(lines).extracting(Box::getAbsY).containsExactly(0, 260, 280);
    }

    /** One dot is left below the last row: a box which touches the bottom of the page is considered as crossing it */
    @ParameterizedTest
    @ValueSource(strings = {"", "td { vertical-align: bottom }", "table { -fs-table-paginate: paginate }", "tr { page-break-inside: avoid }"})
    void tableOfFullPageHeight(String css) {
        String rows = "<thead>" + A + "</thead><tbody>" + B + "</tbody><tfoot>" + C + "</tfoot>";
        Graphics2DRenderer renderer = layout("table { height: 400px } .b { height: 100% }" + css, "", rows, true);
        assertThat(heights(renderer)).containsExactly(20, 359, 20);
        assertThat(renderer.getPanel().getRootLayer().getPages()).hasSize(1);
    }

    @Test
    void tableCrossingPageBreakStretchesLastRow() {
        Graphics2DRenderer renderer = layout(".b { height: 100% }", "<div style='height: 200px'></div>", A + B + C, true);
        assertThat(heights(renderer)).containsExactly(20, 20, 260);
    }

    @Test
    void tableMovedToNextPageDistributesHeight() {
        Graphics2DRenderer renderer = layout(".b { height: 100% } table { page-break-inside: avoid }",
                "<div style='height: 200px'></div>", A + B + C, true);
        assertThat(heights(renderer)).containsExactly(20, 260, 20);
        assertThat(rows(renderer)).extracting(Box::getAbsY).containsExactly(400, 420, 680);
    }

    @Test
    void nestedTable() {
        String nested = "<table style='height: 100px'>" + A + B + C + "</table>";
        String rows = "<tr><td>" + nested + "</td></tr>" + D;
        assertThat(rowHeights(".b { height: 100% } .d { height: 20px }", rows)).containsExactly(280, 20, 60, 20, 20);
    }

    @Test
    void nestedTableInTableWithoutRemainingSpace() {
        String nested = "<table style='height: 400px'>" + A + B + C + "</table>";
        String rows = "<tr><td>" + nested + "</td></tr>" + D;
        assertThat(rowHeights(".b { height: 100% } .d { height: 20px }", rows)).containsExactly(400, 20, 360, 20, 20);
    }

    /** Distribution in the nested table moves its baseline, which makes the outer row higher */
    @Test
    void nestedTableInBaselineAlignedCell() {
        String nested = "<table style='height: 100px'>" +
                "<tr style='height: 100%'><td style='vertical-align: bottom'>x</td></tr>" + A + "</table>";
        String rows = "<tr><td class='base'>" + nested + "</td><td class='base'><div style='height: 160px'></div></td></tr>" +
                B + C;
        String css = "table { height: 400px } .base { vertical-align: baseline } .b { height: 100% } .c { height: 20px }";
        assertThat(rowHeights(css, rows)).containsExactly(240, 80, 20, 140, 20);
    }

    /** Takes forever if every level of nesting doubles the number of layouts */
    @Test
    @Timeout(value = 20, threadMode = SEPARATE_THREAD)
    void deeplyNestedTables() {
        String rows = A + D;
        for (int i = 0; i < 30; i++) {
            rows = "<tr><td><table style='height: " + (100 + 40 * i) + "px'>" + rows + "</table></td></tr>" + D;
        }
        assertThat(rowHeights("table { height: 1300px } .d { height: 20px }", rows)).hasSize(62).startsWith(1280, 1240, 1200);
    }

    private static String row(String cssClass) {
        return "<tr class='" + cssClass + "'><td>x</td></tr>";
    }

    private static List<Integer> rowHeights(String css, String rows) {
        return heights(layout(css, "", rows, false));
    }

    private static List<Integer> heights(Graphics2DRenderer renderer) {
        return rows(renderer).stream().map(Box::getHeight).toList();
    }

    private static List<Box> rows(Graphics2DRenderer renderer) {
        return boxes(renderer.getPanel().getRootBox()).filter(TableRowBox.class::isInstance).toList();
    }

    private static List<Box> lines(Graphics2DRenderer renderer) {
        return rows(renderer).stream().map(row -> row.getChild(0).getChild(0)).toList();
    }

    private static Stream<Box> boxes(Box box) {
        return Stream.concat(Stream.of(box), box.getChildren().stream().flatMap(TableRowHeightTest::boxes));
    }

    private static Graphics2DRenderer layout(String css, String before, String rows, boolean print) {
        String html = "<html xmlns='http://www.w3.org/1999/xhtml'><head><style>" + STYLE + css + "</style></head><body>" +
                before + "<table>" + rows + "</table></body></html>";
        Document document = XMLResource.load(new StringReader(html)).getDocument();
        Graphics2DRenderer renderer = new Graphics2DRenderer(document, "file:/");
        renderer.getSharedContext().setPrint(print);
        renderer.getSharedContext().setInteractive(false);
        renderer.getSharedContext().setDPI(96.0f);
        Graphics2D graphics = new BufferedImage(10, 10, TYPE_INT_ARGB).createGraphics();
        try {
            renderer.layout(graphics, print ? null : new Dimension(400, 400));
        } finally {
            graphics.dispose();
        }
        return renderer;
    }
}
