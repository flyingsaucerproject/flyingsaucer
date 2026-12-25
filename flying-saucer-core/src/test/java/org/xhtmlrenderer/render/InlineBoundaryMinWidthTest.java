package org.xhtmlrenderer.render;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.xhtmlrenderer.resource.XMLResource;
import org.xhtmlrenderer.simple.Graphics2DRenderer;

import java.awt.Dimension;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;

import static java.awt.image.BufferedImage.TYPE_INT_ARGB;
import static java.util.Objects.requireNonNull;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

/**
 * The boundary of an inline box is ignored in finding where a line may break, so a table cell is as narrow as the
 * widest word of its text, not of each of its inline boxes, see
 * <a href="https://github.com/flyingsaucerproject/flyingsaucer/issues/752">issue 752</a>.
 * <p>
 * Each table is as narrow as it goes, so a cell has as many lines as its text has words.
 */
class InlineBoundaryMinWidthTest {
    @ParameterizedTest
    @ValueSource(strings = {
            "aaabbb",
            "aaa<span>bbb</span>",
            "aaa<b>bbb</b>",
            "aaa<span style='color: #06c'>bbb</span>",
            "aaa&#160;bbb",
            "aaa&#160;<span>bbb</span>",
            "<span>aaa</span>bbb",
            "<span>aaa</span><span>bbb</span>",
            "aaa<span><b>bbb</b></span>",
            "aaa<span style='padding-left: 20px'><b>bbb</b></span>",
            "aaa<span>b</span>bb",
    })
    void aWordAcrossInlineBoxesDoesNotBreak(String cell) {
        assertThat(lines(cell, "")).as("the lines of %s", cell).isEqualTo(1);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "aaa <span>bbb</span>",
            "aaa<span> bbb</span>",
            "<span>aaa </span>bbb",
            "<span>aaa</span> <span>bbb</span>",
            "aaa-<span>bbb</span>",
    })
    void aLineBreaksBetweenWordsInDifferentInlineBoxes(String cell) {
        assertThat(lines(cell, "")).as("the lines of %s", cell).isEqualTo(2);
    }

    /** With {@code word-wrap: break-word}, a cell is as narrow as its widest letter, as before. */
    @Test
    void aCellWithWordWrapBreakWordIsAsNarrowAsBefore() {
        assertThat(lines("aaa<span>bbb</span>", "word-wrap: break-word;")).isGreaterThan(1);
    }

    /**
     * The width of the cell is the width of the word: the padding of the span counts once, also where the span has no
     * text of its own before or after the word. A word is measured with the white space after it, as in a text without
     * a span.
     */
    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "aaa<span style='padding-left: 20px'>bbb</span>                | aaabbb",
            "<span style='padding-right: 20px'>aaa</span>bbb               | aaabbb",
            "aaa<span style='padding-left: 20px'><span>bbb</span></span>         | aaabbb",
            "<span style='padding-right: 20px'><span>aaa</span></span>bbb        | aaabbb",
            "aaa<span style='padding-right: 20px'></span>                  | aaa",
            "<span style='padding-left: 20px'></span>aaa                   | aaa",
            "<span style='padding-left: 20px'><span>aaa</span></span>            | aaa",
            "<span style='padding-right: 20px'><span>aaa</span></span>           | aaa",
            "x <span style='padding-left: 20px'><span>aaa</span></span>          | x aaa",
            "<span style='padding-right: 20px'><span>aaa</span></span> x         | aaa x",
    })
    void theMarginBorderAndPaddingOfAnInlineBoxCountInTheWord(String cell, String plain) {
        assertThat(cellWidth(cell)).as("the width of %s", cell).isCloseTo(cellWidth(plain) + 20, within(1));
    }

    /** A nowrap run sets one minimum width, including the image in an icon and label (#795). */
    @ParameterizedTest
    @ValueSource(strings = {
            "aaa <span>bbb</span>",
            "aaa <b>bbb</b>",
            "aaa <b>bbb</b> ",
            "<b style='margin-right: -10px'>aaa<i>bbb</i></b>",
            "<i>aaa</i><b> bbb </b>",
            "aaa<span style='display: inline-block; width: 16px; height: 16px; white-space: normal'></span>bbb",
            "<span style='padding: 0 5px'>aaa <span>bbb</span></span>",
            "<span><img style='width: 16px; height: 16px' " +
                    "src='data:image/gif;base64,R0lGODlhAQABAIAAAP///wAAACwAAAAAAQABAAACAkQBADs='/></span><span>EL-17</span>",
    })
    void nowrapTextFitsTheNarrowestCell(String content) {
        String cell = "<span style='white-space: nowrap'>" + content + "</span>";
        BlockBox box = cellBox(cell, "");
        assertThat(box.getChildCount()).isEqualTo(1);
        assertThat(box.getContentWidth()).isEqualTo(box.getChild(0).getWidth());
    }

    @ParameterizedTest
    @ValueSource(strings = {" ", "<br/>"})
    void aBreakBetweenNowrapRunsStillSeparatesThem(String separator) {
        String run = "<span style='white-space: nowrap'>aaa <span>bbb</span></span>";
        assertThat(cellWidth(run + separator + run)).isEqualTo(cellWidth(run));
    }

    @Test
    void aHyphenBetweenNowrapSiblingsCanBreakOnlyWhereTheParentWraps() {
        String siblings = "<span style='white-space: nowrap'>aaa-</span><span style='white-space: nowrap'>bbb</span>";
        assertThat(lines(siblings, "")).isEqualTo(2);
        BlockBox box = cellBox(siblings, "white-space: nowrap;");
        assertThat(box.getContentWidth()).isEqualTo(box.getChild(0).getWidth());
    }

    @ParameterizedTest
    @ValueSource(strings = {"inline-block", "inline-table"})
    void textMayWrapAfterAnAtomicBoxInAnotherNowrapSpan(String display) {
        String siblings = "<span style='white-space: nowrap'><span style='display: " + display +
                "; width: 100px; height: 10px'></span></span><span style='white-space: nowrap'>bbbb</span>";
        assertThat(cellWidth(siblings)).isEqualTo(100);
        BlockBox box = cellBox(siblings, "white-space: nowrap;");
        assertThat(box.getContentWidth()).isGreaterThan(100).isEqualTo(box.getChild(0).getWidth());
    }

    @ParameterizedTest
    @ValueSource(strings = {"inline-block", "inline-table"})
    void atomsThatMayWrapBetweenEachOtherDoNotGlueToFollowingNowrapText(String display) {
        String atom = "<span style='white-space: nowrap'><span style='display: " + display +
                "; width: 100px; height: 10px'></span></span>";
        String text = "<span style='white-space: nowrap'>bbb</span>";
        assertThat(cellWidth(atom + atom + text)).isEqualTo(100);
        assertThat(cellWidth(atom + atom + atom + text)).isEqualTo(100);
    }

    private static final String ATOM = "<span style='display: inline-block; width: 100px; height: 10px'></span>";
    private static final String NOWRAP = "<span style='white-space: nowrap'>";

    @ParameterizedTest
    @CsvSource({"left, 100, 120", "right, 150, 170"})
    void paddingOnTheSecondAtomStaysWithIt(String side, int atomWidth, int expected) {
        String atom = "<span style='display: inline-block; width: %dpx; height: 10px'></span>".formatted(atomWidth);
        String padded = NOWRAP + "<i style='padding-" + side + ": 20px'>" + atom + "</i></span>";
        assertThat(cellWidth(NOWRAP + ATOM + "</span>" + padded)).isEqualTo(expected);
    }

    @Test
    void anAtomBetweenTwoSpansWithAtomsGluedToTextMayWrapOnBothSides() {
        String glued = NOWRAP + ATOM + "bbb</span>";
        assertThat(cellWidth(glued + NOWRAP + ATOM + "</span>" + glued)).isEqualTo(cellWidth(glued));
    }

    @Test
    void aNowrapSegmentStartingWithTextMovesTogetherWithItsAtom() {
        String small = NOWRAP + "<span style='display: inline-block; width: 20px; height: 10px'></span></span>";
        String middle = NOWRAP + "bbb" + ATOM + "ccc</span>";
        BlockBox box = cellBox(small + middle + small, "text-align: right;");
        assertThat(box.getContentWidth()).isEqualTo(cellWidth(middle));
        assertThat(box.getChildCount()).isEqualTo(3);
        assertThat(box.getChild(1).getWidth()).isEqualTo(box.getContentWidth());
    }

    @ParameterizedTest
    @ValueSource(strings = {"bbb", "<span>bbb</span>"})
    void aWordContinuingIntoNowrapDoesNotReserveItsPrefixTwice(String continuation) {
        String content = "abc" + NOWRAP + continuation + ATOM + "</span>";
        BlockBox box = cellBox(content, "");
        assertThat(box.getChildCount()).isEqualTo(1);
        assertThat(box.getContentWidth()).isEqualTo(box.getChild(0).getWidth());
    }

    @Test
    void aWordContinuingIntoNowrapMovesTogetherWithItsAtom() {
        String word = "abc" + NOWRAP + "bbb" + ATOM + "</span>";
        BlockBox box = cellBox("a " + word, "");
        assertThat(box.getChildCount()).isEqualTo(2);
        assertThat(box.getChild(1).getWidth()).isEqualTo(cellWidth(word));
    }

    @ParameterizedTest
    @ValueSource(strings = {"abc", "abc xyz", "<span>ab</span>c", "<i></i>abc", "<span style='padding-right: 14px'></span>"})
    void aNormalSuffixCanContinueTheLastNowrapSegment(String suffix) {
        String first = NOWRAP + "aaa</span>";
        String second = NOWRAP + ATOM + "bbb</span>";
        BlockBox box = cellBox(first + second + suffix, "text-align: right;");
        assertThat(box.getChild(1).getWidth()).isEqualTo(box.getContentWidth());
    }

    @Test
    void anAtomMayWrapFromTheNextSpanWhoseAtomIsGluedToText() {
        String atom = "<span style='display: inline-block; width: 100px; height: 10px'></span>";
        String nowrap = "<span style='white-space: nowrap'>";
        String content = nowrap + atom + "</span>" + nowrap + atom + "bbb</span>";
        assertThat(cellWidth(content)).isEqualTo(cellWidth(nowrap + atom + "bbb</span>"));
    }

    @ParameterizedTest
    @ValueSource(ints = {100, 120, 150})
    void paddingAfterAnAtomStaysWithItAndDoesNotGlueTheNextSpan(int nextWidth) {
        String atom = "<span style='display: inline-block; width: %dpx; height: 10px'></span>";
        String nowrap = "<span style='white-space: nowrap'>";
        String first = nowrap + "<i style='padding-right: 20px'>" + atom.formatted(100) + "</i></span>";
        String second = nowrap + atom.formatted(nextWidth) + "</span>";
        assertThat(cellWidth(first + second)).isEqualTo(Math.max(120, nextWidth));
    }

    @Test
    void openingPaddingAfterABreakableNowrapTextBelongsToTheFollowingRun() {
        String first = "<span style='white-space: nowrap'>a-</span>";
        String second = "<span style='white-space: nowrap; padding-left: 20px'><b>b</b></span>";
        assertThat(cellWidth(first + second)).isEqualTo(cellWidth(second));

        String atom = "<span style='white-space: nowrap'><span style='display: inline-block; " +
                "width: 100px; height: 10px'></span></span>";
        String nested = "<span style='white-space: nowrap'><span style='padding-left: 20px'><b>bbb</b></span></span>";
        assertThat(cellWidth(atom + nested)).isEqualTo(100);
        assertThat(cellWidth(atom + atom + nested)).isEqualTo(100);

        String normal = "<span style='white-space: normal'>ccc</span>";
        String nowrapText = "<span style='white-space: nowrap'>aaa</span>";
        assertThat(cellWidth(atom + atom + normal)).isEqualTo(100);
        assertThat(cellWidth(nowrapText + atom + atom)).isEqualTo(cellWidth(nowrapText + atom));

        String glued = "<span style='white-space: nowrap'>aaa" +
                "<span style='display: inline-block; width: 16px; height: 16px'></span></span>";
        String smallerAtom = "<span style='white-space: nowrap'><span style='display: inline-block; " +
                "width: 30px; height: 10px'></span></span>";
        assertThat(cellWidth(glued + smallerAtom)).isEqualTo(cellWidth(glued));
    }

    @ParameterizedTest
    @ValueSource(strings = {"inline-block", "inline-table"})
    void atomicBoxesInSeparateNowrapSpansMayWrap(String display) {
        String span = "<span style='white-space: nowrap'><span style='display: " + display +
                "; width: 100px; height: 10px'></span></span>";
        assertThat(cellWidth(span + span)).isEqualTo(100);
        assertThat(cellWidth("one " + span + span)).isEqualTo(100);
        BlockBox padded = cellBox("<span style='padding-right: 14px'></span>" + span + span, "text-align: right;");
        assertThat(padded.getChild(0).getX()).isNotNegative();
        assertThat(cellBox(span + span, "white-space: nowrap;").getContentWidth()).isEqualTo(200);
    }

    @Test
    void paddingAfterAnAtomicBoxStillFits() {
        String first = "<span style='white-space: nowrap'><i style='display: inline-block; width: 10px; height: 1px'></i></span>";
        String second = "<span style='white-space: nowrap; padding-right: 20px'>" +
                "<i style='display: inline-block; width: 100px; height: 1px'></i></span>";
        BlockBox box = cellBox(first + second, "text-align: right;");
        assertThat(box.getChild(0).getX()).isNotNegative();
    }

    @Test
    void aFloatCanReduceTheSpaceAvailableToFollowingAtomicBoxes() {
        String prefix = "<span style='float: right; width: 8px; height: 85px'></span><span></span>";
        String atom = "<span style='white-space: nowrap'><i style='display: inline-block; width: 60px; height: 8px'></i></span>";
        BlockBox box = cellBox(prefix + atom + atom, "text-align: right;");
        assertThat(box.getChild(0).getX()).isNotNegative();
    }

    @Test
    void theMaximumIncludesTheFinalNowrapRunAcrossAClearedFloat() {
        String content = "<span style='display: inline-block; white-space: nowrap'>" +
                "aaa<span style='float: left; clear: both; width: 1px; height: 1px'></span>aaa</span>";
        BlockBox box = cellBox(content, "");
        assertThat(box.getMaxWidth()).isGreaterThanOrEqualTo(box.getMinWidth());
        assertThat(box.getChild(0).getWidth()).isEqualTo(box.getContentWidth());
    }

    @Test
    void trimmingNormalTextDoesNotShrinkTheFollowingNowrapPadding() {
        String padding = "<span style='white-space: nowrap; padding: 0 10px'><span style='padding: 0 10px'></span></span>";
        assertThat(cellWidth("a " + padding)).isEqualTo(40);
    }

    @Test
    void aSpaceBeforeAForcedBreakStillFits() {
        BlockBox box = cellBox("aaa <br/>bbb", "white-space: nowrap;");
        assertThat(box.getContentWidth()).isGreaterThanOrEqualTo(box.getChild(0).getWidth());
    }

    @Test
    void aChangeOfWhiteSpaceInsideAnInlineStillAllowsForItsEdges() {
        String content = "<span style='white-space: nowrap; padding: 0 8px; border: 2px solid'>aaa " +
                "<i style='white-space: normal'><span style='display: inline-block; width: 16px; height: 16px'></span></i>bbb</span>";
        assertThat(cellWidth(content)).isGreaterThanOrEqualTo(cellWidth("aaa") + 20);
    }

    @Test
    void aNegativeMarginCannotReduceTheMinimumOfAnInlineBlock() {
        String content = "<span style='display: inline-block; width: 100px; height: 1px'></span>" +
                "<span style='margin-right: -80px'></span>";
        BlockBox box = cellBox(content, "white-space: nowrap;");
        assertThat(box.getMinWidth()).isEqualTo(100);
        assertThat(box.getMaxWidth()).isGreaterThanOrEqualTo(box.getMinWidth());
    }

    @Test
    void theMaximumIncludesTheWholeNowrapRunBeforeABreak() {
        BlockBox box = cellBox("<span style='white-space: nowrap'>aaa<span>bbb </span></span><br/>x", "text-align: right;");
        assertThat(box.getChild(0).getX()).isNotNegative();
        assertThat(box.getMaxWidth()).isGreaterThanOrEqualTo(box.getMinWidth());
    }

    private static int lines(String cell, String cellStyle) {
        return cellBox(cell, cellStyle).getChildCount();
    }

    private static int cellWidth(String cell) {
        return cellBox(cell, "").getContentWidth();
    }

    private static BlockBox cellBox(String cell, String cellStyle) {
        String html = """
                <html xmlns="http://www.w3.org/1999/xhtml">
                  <head>
                    <style>
                      body { margin: 0; font: 16px sans-serif; }
                      table { border-collapse: collapse; width: 1px; }
                      td { padding: 0; %s }
                    </style>
                  </head>
                  <body><table><tr><td id="cell">%s</td></tr></table></body>
                </html>
                """.formatted(cellStyle, cell);
        Graphics2DRenderer renderer = new Graphics2DRenderer(XMLResource.load(html).getDocument(), "");
        BufferedImage image = new BufferedImage(500, 500, TYPE_INT_ARGB);
        Graphics2D g = image.createGraphics();
        try {
            renderer.layout(g, new Dimension(500, 500));
        } finally {
            g.dispose();
        }
        return (BlockBox) requireNonNull(renderer.getSharedContext().getBoxById("cell"));
    }
}
