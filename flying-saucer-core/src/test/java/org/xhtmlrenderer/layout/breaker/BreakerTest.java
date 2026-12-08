package org.xhtmlrenderer.layout.breaker;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.xhtmlrenderer.css.constants.IdentValue;
import org.xhtmlrenderer.css.style.CalculatedStyle;
import org.xhtmlrenderer.extend.FontContext;
import org.xhtmlrenderer.extend.TextRenderer;
import org.xhtmlrenderer.layout.LayoutContext;
import org.xhtmlrenderer.layout.LineBreakContext;
import org.xhtmlrenderer.layout.SharedContext;
import org.xhtmlrenderer.render.FSFont;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockingDetails;
import static org.mockito.Mockito.when;

/**
 * The width {@link Breaker} gives a line is the width that decided the line fits, see
 * <a href="https://github.com/flyingsaucerproject/flyingsaucer/issues/742">issue 742</a>.
 * <p>
 * The text renderer of these tests loses a pixel on every text it measures, as rounding can: a text measured whole is
 * wider than its parts added up.
 */
class BreakerTest {
    private final SharedContext sharedContext = mock();
    private final FontContext fontContext = mock();
    private final LayoutContext c = mock();
    private final CalculatedStyle style = mock();
    private final FSFont font = mock();
    @SuppressWarnings("rawtypes")
    private final TextRenderer textRenderer = mock();

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        when(c.getSharedContext()).thenReturn(sharedContext);
        when(c.getFontContext()).thenReturn(fontContext);
        when(c.getTextRenderer()).thenReturn(textRenderer);
        when(sharedContext.getLineBreakingStrategy()).thenReturn(new DefaultLineBreakingStrategy());
        when(textRenderer.getWidth(any(), any(), anyString())).thenAnswer(invocation -> width(invocation.getArgument(2)));
        when(style.getFSFont(c)).thenReturn(font);
        when(style.getWhitespace()).thenReturn(IdentValue.NORMAL);
        when(style.getWordBreak()).thenReturn(IdentValue.NORMAL);
        when(style.getWordWrap()).thenReturn(IdentValue.NORMAL);
    }

    /**
     * A line which fits by the widths of its words keeps that width, not the larger one of the line measured whole.
     */
    @Test
    void aLineWhichFitsKeepsTheWidthItFitsBy() {
        // "A " + "line " + "of " + "a " + "cell." measure 11 + 29 + 17 + 11 + 29 = 97, the line whole 101
        LineBreakContext context = new LineBreakContext("A line of a cell.", null);

        Breaker.breakText(c, context, 97, 97, style);

        assertThat(context.getEnd()).isEqualTo(17);
        assertThat(context.getWidth()).isEqualTo(97);
        assertThat(context.isNeedsNewLine()).isFalse();
    }

    /**
     * A line which wraps keeps the width its words fit by, not the larger one of its text measured whole.
     */
    @Test
    void aLineWhichWrapsKeepsTheWidthItFitsBy() {
        // "A line of a " fits 68 by its words, 71 measured whole; "cell." does not fit after it
        LineBreakContext context = new LineBreakContext("A line of a cell.", null);

        Breaker.breakText(c, context, 68, 68, style);

        assertThat(context.getEnd()).isEqualTo(12);
        assertThat(context.getWidth()).isEqualTo(68);
        assertThat(context.isNeedsNewLine()).isTrue();
    }

    /**
     * A hyphen counts where the line ends at it, and nowhere before.
     */
    @Test
    void aHyphenCountsOnlyWhereTheLineEnds() {
        when(sharedContext.getLineBreakingStrategy()).thenReturn((text, lang, s) -> breakPoints(
                new BreakPoint(3, "-"), new BreakPoint(6, "-"), new BreakPoint(9)));

        LineBreakContext fits = new LineBreakContext("abcdefghi", null);
        Breaker.breakText(c, fits, 100, 100, style);
        // "abc" + "def" + "ghi": no hyphen is printed when the line does not end at one
        assertThat(fits.getWidth()).isEqualTo(17 + 17 + 17);

        LineBreakContext wraps = new LineBreakContext("abcdefghi", null);
        Breaker.breakText(c, wraps, 45, 45, style);
        // "abc" + "def-" fits 40, "ghi" would take it to 51: the line ends at the hyphen after "def"
        assertThat(wraps.getMaster()).isEqualTo("abcdefghi");
        assertThat(wraps.getEnd()).isEqualTo(6);
        assertThat(wraps.hyphen()).isEqualTo("-");
        assertThat(wraps.getCalculatedSubstring()).isEqualTo("abcdef-");
        assertThat(wraps.getWidth()).isEqualTo(17 + 23);
    }

    /**
     * A line which fits whole is as wide as all of its text, also where the break points do not reach its end.
     */
    @Test
    void aLineWhichFitsCountsTheTextAfterItsLastBreakPoint() {
        when(sharedContext.getLineBreakingStrategy()).thenReturn((text, lang, s) -> breakPoints(new BreakPoint(4)));

        LineBreakContext context = new LineBreakContext("abcdefghi", null);
        Breaker.breakText(c, context, 100, 100, style);

        // "abcd" + "efghi", the text after the last break point included
        assertThat(context.getEnd()).isEqualTo(9);
        assertThat(context.getWidth()).isEqualTo(23 + 29);
        assertThat(context.isNeedsNewLine()).isFalse();
    }

    /**
     * A line without any break point which fits is as wide as its text.
     */
    @Test
    void aLineWithoutBreakPointsWhichFitsIsAsWideAsItsText() {
        when(sharedContext.getLineBreakingStrategy()).thenReturn((text, lang, s) -> breakPoints());

        LineBreakContext context = new LineBreakContext("abcdefghi", null);
        Breaker.breakText(c, context, 100, 100, style);

        assertThat(context.getEnd()).isEqualTo(9);
        assertThat(context.getWidth()).isEqualTo(53);
    }

    /**
     * A line which ends at a hyphen prints it after its text, but does not insert it into the text: that would copy all
     * the text for each hyphenated line, and take time quadratic in its length, see
     * <a href="https://github.com/flyingsaucerproject/flyingsaucer/issues/757">issue 757</a>.
     */
    @Test
    void hyphenatedLinesLeaveTheTextAsItIs() {
        when(sharedContext.getLineBreakingStrategy()).thenReturn((text, lang, s) -> breakPoints(
                IntStream.rangeClosed(1, text.length() / 3).mapToObj(i -> new BreakPoint(3 * i, "-")).toArray(BreakPoint[]::new)));
        String text = "abcdef".repeat(300);
        LineBreakContext context = new LineBreakContext(text, null);

        List<String> lines = new ArrayList<>();
        do {
            context.reset();
            // "abc" + "def-" fits 40, "ghi" would take it to 51: each line ends at the hyphen after "def"
            Breaker.breakText(c, context, 45, 45, style);
            lines.add(context.getCalculatedSubstring());
            context.setStart(context.getEnd());
        } while (!context.isFinished());

        assertThat(context.getMaster()).isSameAs(text);
        assertThat(lines).hasSize(300);
        assertThat(lines.subList(0, 299)).containsOnly("abcdef-");
        assertThat(lines.get(299)).isEqualTo("abcdef");
    }

    /**
     * A line which fits whole gets no hyphen, so the hyphen of its last break point does not count.
     */
    @Test
    void aLineWhichFitsDoesNotCountTheHyphenOfItsLastBreakPoint() {
        when(sharedContext.getLineBreakingStrategy()).thenReturn((text, lang, s) -> breakPoints(
                new BreakPoint(3, "-"), new BreakPoint(9, "-")));

        LineBreakContext context = new LineBreakContext("abcdefghi", null);
        Breaker.breakText(c, context, 100, 100, style);

        assertThat(context.hyphen()).isEmpty();
        assertThat(context.getWidth()).isEqualTo(17 + 35);
    }

    /**
     * The hyphen of a break point at the end of the text is never printed, so it does not decide whether the line fits.
     */
    @Test
    void aHyphenAtTheEndOfTheTextDoesNotDecideWhetherTheLineFits() {
        when(sharedContext.getLineBreakingStrategy()).thenReturn((text, lang, s) -> breakPoints(
                new BreakPoint(3, "-"), new BreakPoint(9, "-")));

        LineBreakContext context = new LineBreakContext("abcdefghi", null);
        // "abc" + "defghi" is 52, with the hyphen after it 58
        Breaker.breakText(c, context, 52, 52, style);

        assertThat(context.hyphen()).isEmpty();
        assertThat(context.getEnd()).isEqualTo(9);
        assertThat(context.getWidth()).isEqualTo(52);
        assertThat(context.isNeedsNewLine()).isFalse();
    }

    /**
     * The text after the last break point decides whether the line fits: where it does not, the line wraps at that break point.
     */
    @Test
    void aLineWrapsWhereTheTextAfterItsLastBreakPointDoesNotFit() {
        when(sharedContext.getLineBreakingStrategy()).thenReturn((text, lang, s) -> breakPoints(new BreakPoint(4)));

        LineBreakContext context = new LineBreakContext("abcdefghi", null);
        // "abcd" is 23 and fits, "efghi" takes it to 52
        Breaker.breakText(c, context, 30, 30, style);

        assertThat(context.getEnd()).isEqualTo(4);
        assertThat(context.getWidth()).isEqualTo(23);
        assertThat(context.isNeedsNewLine()).isTrue();
    }

    /**
     * A text without any break point which does not fit is unbreakable, as a long word is.
     */
    @Test
    void aTextWithoutBreakPointsWhichDoesNotFitIsUnbreakable() {
        when(sharedContext.getLineBreakingStrategy()).thenReturn((text, lang, s) -> breakPoints());

        LineBreakContext context = new LineBreakContext("abcdefghi", null);
        Breaker.breakText(c, context, 30, 30, style);

        assertThat(context.getEnd()).isEqualTo(9);
        assertThat(context.getWidth()).isEqualTo(53);
        assertThat(context.isNeedsNewLine()).isTrue();
        assertThat(context.isUnbreakable()).isTrue();
    }

    /**
     * A first word which does not fit is unbreakable, and the words after it go to the next line.
     */
    @Test
    void aFirstWordWhichDoesNotFitEndsTheLine() {
        LineBreakContext context = new LineBreakContext("abcdefg hi", null);
        Breaker.breakText(c, context, 20, 20, style);

        assertThat(context.getEnd()).isEqualTo(8);
        assertThat(context.getWidth()).isEqualTo(47);
        assertThat(context.isNeedsNewLine()).isTrue();
        assertThat(context.isUnbreakable()).isTrue();
    }

    /**
     * A first syllable which does not fit ends the line with its hyphen.
     */
    @Test
    void aFirstSyllableWhichDoesNotFitEndsWithItsHyphen() {
        when(sharedContext.getLineBreakingStrategy()).thenReturn((text, lang, s) -> breakPoints(
                new BreakPoint(6, "-"), new BreakPoint(9)));

        LineBreakContext context = new LineBreakContext("abcdefghi", null);
        Breaker.breakText(c, context, 20, 20, style);

        assertThat(context.getMaster()).isEqualTo("abcdefghi");
        assertThat(context.getEnd()).isEqualTo(6);
        assertThat(context.hyphen()).isEqualTo("-");
        assertThat(context.getCalculatedSubstring()).isEqualTo("abcdef-");
        assertThat(context.getWidth()).isEqualTo(41);
        assertThat(context.isUnbreakable()).isTrue();
    }

    /**
     * A line broken between any two characters is as wide as its text rendered whole: its characters measured one by
     * one are what a break may fall between, not what the line is drawn as.
     */
    @Test
    void aLineBrokenAnywhereWhichFitsKeepsTheWidthOfItsText() {
        when(style.getWordBreak()).thenReturn(IdentValue.BREAK_ALL);

        LineBreakContext context = new LineBreakContext("abcdefghij", null);
        Breaker.breakText(c, context, 100, 100, style);

        // Ten characters measure 5 each, 50 added up, and 59 rendered whole
        assertThat(context.getEnd()).isEqualTo(10);
        assertThat(context.getWidth()).isEqualTo(59);
        assertThat(context.isNeedsNewLine()).isFalse();
    }

    /**
     * A line broken between any two characters ends where its text rendered whole still fits.
     */
    @Test
    void aLineBrokenAnywhereEndsWhereItsTextStillFits() {
        when(style.getWordBreak()).thenReturn(IdentValue.BREAK_ALL);

        LineBreakContext context = new LineBreakContext("abcdefghij", null);
        // "abcde" renders 29 and fits; six characters would add up to 30, but render 35
        Breaker.breakText(c, context, 30, 30, style);

        assertThat(context.getEnd()).isEqualTo(5);
        assertThat(context.getWidth()).isEqualTo(29);
        assertThat(context.isNeedsNewLine()).isTrue();
    }

    /**
     * A line broken between any two characters holds one character where not even one fits, and the text after it goes
     * to the next line.
     */
    @Test
    void aLineBrokenAnywhereHoldsOneCharacterWhereNoneFits() {
        when(style.getWordBreak()).thenReturn(IdentValue.BREAK_ALL);

        LineBreakContext context = new LineBreakContext("abc", null);
        Breaker.breakText(c, context, 3, 3, style);

        assertThat(context.getEnd()).isEqualTo(1);
        assertThat(context.getWidth()).isEqualTo(5);
        assertThat(context.isNeedsNewLine()).isTrue();
    }

    /**
     * A word which does not fit a line on its own is broken between its characters with {@code word-wrap: break-word},
     * and that line too is as wide as its text rendered whole.
     */
    @Test
    void aWordBrokenByBreakWordEndsWhereItsTextStillFits() {
        when(style.getWordWrap()).thenReturn(IdentValue.BREAK_WORD);

        LineBreakContext context = new LineBreakContext("abcdefghij", null);
        Breaker.breakText(c, context, 30, 30, style);

        assertThat(context.getEnd()).isEqualTo(5);
        assertThat(context.getWidth()).isEqualTo(29);
        assertThat(context.isNeedsNewLine()).isTrue();
    }

    /**
     * A line broken between any two characters measures a few prefixes of the text, not the whole remaining text and
     * every prefix of the line: a long text without break points, such as base64 in a table cell, would otherwise cost
     * time quadratic in its length.
     */
    @Test
    void aLineBrokenAnywhereMeasuresFewPrefixes() {
        when(style.getWordBreak()).thenReturn(IdentValue.BREAK_ALL);
        String text = "x".repeat(10_000);

        LineBreakContext context = new LineBreakContext(text, null);
        // 50 characters render 299 and fit, 51 render 305
        Breaker.breakText(c, context, 300, 300, style);

        assertThat(context.getEnd()).isEqualTo(50);
        assertThat(context.getWidth()).isEqualTo(299);
        List<String> measured = mockingDetails(textRenderer).getInvocations().stream()
                .filter(invocation -> invocation.getMethod().getName().equals("getWidth"))
                .map(invocation -> (String) invocation.getArgument(2))
                .toList();
        assertThat(measured).hasSizeLessThan(20);
        assertThat(measured.stream().mapToInt(String::length).sum()).isLessThan(1_000);
    }

    /**
     * The last line of a text in {@code white-space: pre-wrap} is measured whole only where it fits: a long text without
     * a newline would otherwise be measured to its end for each of its lines, and take time quadratic in its length,
     * see <a href="https://github.com/flyingsaucerproject/flyingsaucer/issues/757">issue 757</a>.
     */
    @Test
    void aLongPreWrapLineMeasuresFewPrefixes() {
        when(style.getWhitespace()).thenReturn(IdentValue.PRE_WRAP);
        String text = "word ".repeat(2_000);

        LineBreakContext context = new LineBreakContext(text, null);
        // "word " measures 29: ten of them fit by their parts (290), eleven do not (319)
        Breaker.breakText(c, context, 300, 300, style);

        assertThat(context.getEnd()).isEqualTo(50);
        assertThat(context.getWidth()).isEqualTo(290);
        assertThat(context.isNeedsNewLine()).isTrue();
        List<String> measured = mockingDetails(textRenderer).getInvocations().stream()
                .filter(invocation -> invocation.getMethod().getName().equals("getWidth"))
                .map(invocation -> (String) invocation.getArgument(2))
                .toList();
        assertThat(measured.stream().mapToInt(String::length).sum()).isLessThan(1_000);
    }

    /** A line which starts in the middle of the text wraps at its break points as if the text started there. */
    @Test
    void aLineFromTheMiddleOfTheTextWrapsAtItsBreakPoints() {
        // "A line of a " fits 68 by its words; "cell." does not fit after it
        LineBreakContext context = new LineBreakContext("A cell. A line of a cell.", null);
        context.setStart(8);

        Breaker.breakText(c, context, 68, 68, style);

        assertThat(context.getEnd()).isEqualTo(20);
        assertThat(context.getWidth()).isEqualTo(68);
        assertThat(context.isNeedsNewLine()).isTrue();
    }

    /** A line broken anywhere which starts in the middle of the text ends where its own text still fits. */
    @Test
    void aLineBrokenAnywhereFromTheMiddleOfTheTextEndsWhereItsTextStillFits() {
        when(style.getWordBreak()).thenReturn(IdentValue.BREAK_ALL);
        LineBreakContext context = new LineBreakContext("yy" + "x".repeat(100), null);
        context.setStart(2);

        // 50 characters render 299 and fit, 51 render 305
        Breaker.breakText(c, context, 300, 300, style);

        assertThat(context.getEnd()).isEqualTo(52);
        assertThat(context.getWidth()).isEqualTo(299);
        assertThat(context.isNeedsNewLine()).isTrue();
    }

    /** An empty text broken anywhere fits, with the width of nothing. */
    @Test
    void anEmptyTextBrokenAnywhereFits() {
        when(style.getWordBreak()).thenReturn(IdentValue.BREAK_ALL);

        LineBreakContext context = new LineBreakContext("", null);
        Breaker.breakText(c, context, 30, 30, style);

        assertThat(context.getEnd()).isZero();
        assertThat(context.getWidth()).isZero();
        assertThat(context.isNeedsNewLine()).isFalse();
    }

    /**
     * A {@code <br>} (a newline with no text before it) ends a line which already overflows, as with
     * {@code white-space: nowrap}, instead of moving to the next line and making it empty, see
     * <a href="https://github.com/flyingsaucerproject/flyingsaucer/issues/491">issue 491</a>.
     */
    @Test
    void aNewlineEndsALineWhichAlreadyOverflows() {
        when(style.getWhitespace()).thenReturn(IdentValue.PRE_LINE);

        LineBreakContext context = new LineBreakContext("\n", null);
        Breaker.breakText(c, context, -50, 100, style);

        assertThat(context.getEnd()).isEqualTo(1);
        assertThat(context.getWidth()).isZero();
        assertThat(context.isNeedsNewLine()).isTrue();
        assertThat(context.isEndsOnNL()).isTrue();
    }

    /**
     * A last part made only of spaces leaves the text before it the sum of its parts, as everywhere else: the text
     * measured whole would not fit.
     */
    @Test
    void aLineEndingWithAPartMadeOnlyOfSpacesFitsByItsParts() {
        when(sharedContext.getLineBreakingStrategy()).thenReturn((text, lang, s) -> breakPoints(
                new BreakPoint(3), new BreakPoint(6), new BreakPoint(7)));

        LineBreakContext context = new LineBreakContext("ab cd \u2003", null);
        // "ab " + "cd" is 17 + 11, "ab cd" measured whole 29. The spaces after it hang: " " + "\u2003" add 6 + 5.
        Breaker.breakText(c, context, 28, 28, style);

        assertThat(context.getEnd()).isEqualTo(7);
        assertThat(context.getWidth()).isEqualTo(17 + 17 + 5);
        assertThat(context.hangingWidth()).isEqualTo(6 + 5);
        assertThat(context.isNeedsNewLine()).isFalse();
    }

    /**
     * Where spaces disappear after the hanging ones, the line measures its text again whole: the hanging spaces count
     * from that width, so that the line less them is as wide as its text by its parts.
     */
    @Test
    void theHangingSpacesCountFromTheTextMeasuredAgainWhole() {
        when(sharedContext.getLineBreakingStrategy()).thenReturn((text, lang, s) -> breakPoints(
                new BreakPoint(3), new BreakPoint(7)));

        LineBreakContext context = new LineBreakContext("ab cd\u2003 ", null);
        // The final space disappears, and "ab cd\u2003" measures 35 whole. Its text "ab " + "cd" is 17 + 11.
        Breaker.breakText(c, context, 28, 28, style);

        assertThat(context.getEnd()).isEqualTo(7);
        assertThat(context.hangingWidth()).isEqualTo(35 - (17 + 11));
        assertThat(context.isNeedsNewLine()).isFalse();
    }

    /**
     * Where the spaces at the end of the line disappear, the line measures its text again whole: the line fits only if
     * that width fits too.
     */
    @Test
    void aLineWhoseSpacesDisappearFitsByItsTextMeasuredAgainWhole() {
        LineBreakContext context = new LineBreakContext("ab cd ", null);
        // "ab " + "cd" is 17 + 11, but "ab cd" measures 29 whole once the final space is removed
        Breaker.breakText(c, context, 28, 28, style);

        assertThat(context.getEnd()).isEqualTo(3);
        assertThat(context.isNeedsNewLine()).isTrue();
    }

    /** The spaces before a new line which does not fit do not hang on the shorter line the text breaks into. */
    @Test
    void theSpacesBeforeANewLineWhichDoesNotFitDoNotHangOnAShorterLine() {
        when(style.getWhitespace()).thenReturn(IdentValue.PRE_WRAP);
        when(style.getWordBreak()).thenReturn(IdentValue.BREAK_ALL);

        LineBreakContext context = new LineBreakContext("AAAA   \n", null);
        // "AA" measures 11 and fits, "AAA" measures 17
        Breaker.breakText(c, context, 12, 12, style);

        assertThat(context.getEnd()).isEqualTo(2);
        assertThat(context.hangingWidth()).isZero();
    }

    /**
     * A line measures the spaces which hang or disappear at its end only at the break point it ends at: at each break
     * point, that would measure the line again from its start, and take time quadratic in its length.
     */
    @Test
    void aLineMeasuresItsTrailingSpacesOnlyWhereItEnds() {
        String text = "w　 ".repeat(1_000);

        LineBreakContext context = new LineBreakContext(text, null);
        // "w　 " measures 17: the line wraps after about 176 of them
        Breaker.breakText(c, context, 3_000, 3_000, style);

        assertThat(context.isNeedsNewLine()).isTrue();
        int breakPoints = context.getEnd() / 3;
        List<String> measured = mockingDetails(textRenderer).getInvocations().stream()
                .filter(invocation -> invocation.getMethod().getName().equals("getWidth"))
                .map(invocation -> (String) invocation.getArgument(2))
                .toList();
        assertThat(measured).hasSizeLessThan(breakPoints + 10);
        assertThat(measured.stream().mapToInt(String::length).sum()).isLessThan(4 * context.getEnd());
    }

    private static int width(String text) {
        return Math.max(0, 6 * text.codePointCount(0, text.length()) - 1);
    }

    private static BreakPointsProvider breakPoints(BreakPoint... points) {
        Iterator<BreakPoint> iterator = List.of(points).iterator();
        return () -> iterator.hasNext() ? iterator.next() : BreakPoint.DONE;
    }
}
