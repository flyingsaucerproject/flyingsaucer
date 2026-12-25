/*
 * Breaker.java
 * Copyright (c) 2004, 2005 Torbjoern Gannholm,
 * Copyright (c) 2005 Wisconsin Court System
 *
 * This program is free software; you can redistribute it and/or
 * modify it under the terms of the GNU Lesser General Public License
 * as published by the Free Software Foundation; either version 2.1
 * of the License, or (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU Lesser General Public License for more details.
 *
 * You should have received a copy of the GNU Lesser General Public License
 * along with this program; if not, write to the Free Software
 * Foundation, Inc., 59 Temple Place - Suite 330, Boston, MA 02111-1307, USA.
 *
 */
package org.xhtmlrenderer.layout.breaker;

import com.google.errorprone.annotations.CheckReturnValue;
import org.jspecify.annotations.Nullable;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.Text;
import org.xhtmlrenderer.css.constants.IdentValue;
import org.xhtmlrenderer.css.style.CalculatedStyle;
import org.xhtmlrenderer.layout.LayoutContext;
import org.xhtmlrenderer.layout.LineBreakContext;
import org.xhtmlrenderer.layout.TextUtil;
import org.xhtmlrenderer.layout.WhitespaceStripper;
import org.xhtmlrenderer.render.FSFont;

import java.text.BreakIterator;
import java.util.ArrayList;
import java.util.List;

import static org.xhtmlrenderer.layout.TextUtil.collapsedEnd;
import static org.xhtmlrenderer.layout.TextUtil.collapsesSpaces;
import static org.xhtmlrenderer.layout.TextUtil.visibleEnd;

/**
 * A utility class that scans the text of a single inline box, looking for the
 * next break point.
 * @author Torbjoern Gannholm
 */
public class Breaker {

    private static final String DEFAULT_LANGUAGE = System.getProperty("org.xhtmlrenderer.layout.breaker.default-language", "en");

    public static void breakFirstLetter(LayoutContext c, LineBreakContext context,
            int avail, CalculatedStyle style) {
        FSFont font = style.getFSFont(c);
        context.setEnd(getFirstLetterEnd(context.getMaster(), context.getStart()));
        context.setWidth(TextUtil.textWidth(c, style, font, context.getCalculatedSubstring()));

        if (context.getWidth() > avail) {
            context.setNeedsNewLine(true);
            context.setUnbreakable(true);
        }
    }

    private static int getFirstLetterEnd(String text, int start) {
        boolean letterFound = false;
        int end = text.length();
        char currentChar;
        for ( int i = start; i < end; i++ ) {
            currentChar = text.charAt(i);
            if (!TextUtil.isFirstLetterSeparatorChar(currentChar)) {
                if (letterFound) {
                    return i;
                } else {
                    letterFound = true;
                }
            }
        }
        return end;
    }

    public static void breakText(LayoutContext c,
            LineBreakContext context, int avail, int fullLineWidth, CalculatedStyle style) {
        breakText(c, context, avail, fullLineWidth, style, 0);
    }

    /**
     * Breaks the text as {@link #breakText(LayoutContext, LineBreakContext, int, int, CalculatedStyle)} does, where the
     * text after it continues with no break point for {@code gluedWidthAfter} (the text of the next inline box, see
     * {@code org.xhtmlrenderer.layout.InlineBoundaryBreaks}): the line ends with the text only if that fits as well.
     */
    public static void breakText(LayoutContext c,
            LineBreakContext context, int avail, int fullLineWidth, CalculatedStyle style, int gluedWidthAfter) {
        breakText(c, context, avail, fullLineWidth, style, gluedWidthAfter, 0);
    }

    /**
     * Breaks the text as {@link #breakText(LayoutContext, LineBreakContext, int, int, CalculatedStyle, int)} does, where
     * {@code avail} keeps {@code endEdges} for the right margin, border and padding of the inline boxes which end with
     * the text. A preformatted text before a new line does not end those boxes, so it may take that width.
     */
    public static void breakText(LayoutContext c, LineBreakContext context, int avail, int fullLineWidth,
                                 CalculatedStyle style, int gluedWidthAfter, int endEdges) {
        breakText(c, context, avail, fullLineWidth, style, new Continuation(gluedWidthAfter != 0, gluedWidthAfter), endEdges);
    }

    /** Content without an intervening break point. Negative margins can cancel the width of glued content. */
    public record Continuation(boolean glued, int width) {
        public static final Continuation NONE = new Continuation(false, 0);
    }

    public static void breakText(LayoutContext c, LineBreakContext context, int avail, int fullLineWidth,
                                 CalculatedStyle style, Continuation continuation, int endEdges) {
        FSFont font = style.getFSFont(c);
        IdentValue whitespace = style.getWhitespace();
        context.setHyphen("");

        // ====== handle nowrap
        if (whitespace == IdentValue.NOWRAP) {
            context.setEnd(context.getLast());
            String text = context.getCalculatedSubstring();
            context.setWidth(TextUtil.textWidth(c, style, font, text));
            // A space at the end of the line disappears or hangs (CSS Text 3, § 4.1.3): it counts only where text is glued
            // after it. A right border or padding after it keeps a space separator from hanging (CSS Text 3, § 8.2).
            Visible visible = !continuation.glued()
                    ? visible(c, style, font, context.getMaster(), context.getStart(), List.of(new Part(context.getStart(), 0)),
                            context.getEnd(), context.getWidth(), context.edgeAfterText())
                    : new Visible(context.getWidth());
            context.setHangingWidth(visible.hanging());
            checkGluedWidthFits(context, visible.endWidth(), avail, continuation.width());
            return;
        }

        //check if we should break on the next newline
        if (whitespace == IdentValue.PRE ||
                whitespace == IdentValue.PRE_WRAP ||
                whitespace == IdentValue.PRE_LINE) {
            String master = context.getMaster();
            int eol = master.indexOf(WhitespaceStripper.EOL, context.getStart());
            if (eol > -1) {
                context.setEnd(eol + 1);
                context.setWidth(TextUtil.textWidth(c, style, font, master.substring(context.getStart(), eol)));
                context.setNeedsNewLine(true);
                context.setEndsOnNL(true);
                if (whitespace != IdentValue.PRE && eol > context.getStart()) {
                    // The spaces before the new line may hang: see LineBox.findHangingWidth
                    context.setHangingWidth(visible(c, style, font, master, context.getStart(),
                            List.of(new Part(context.getStart(), 0)), eol, context.getWidth(), false).hanging());
                }
                if (whitespace == IdentValue.PRE && eol > context.getStart()) {
                    // The text before the new line may not break: it moves whole to the next line if it does not fit
                    checkGluedWidthFits(context, context.getWidth(), avail + endEdges, 0);
                }
            } else if (whitespace == IdentValue.PRE) {
                context.setEnd(context.getLast());
                context.setWidth(TextUtil.textWidth(c, style, font, context.getCalculatedSubstring()));
                checkGluedWidthFits(context, context.getWidth(), avail, continuation.width());
            } else {
                // The last line: its box asks for its width measured whole (InlineBox.calcMaxWidthFromLineLength), which
                // may be less than its parts added up, so it is measured whole here too before it is broken (#742)
                int width = widthUpTo(c, style, font, master, context.getStart(), avail);
                if (width + continuation.width() <= avail) {
                    context.setEnd(context.getLast());
                    context.setWidth(width);
                    if (!continuation.glued()) {
                        // The space separators at the end hang here too: they do not count for the alignment. Where the
                        // line ends at a forced break, LineBox.findHangingWidth decides how much of them hangs.
                        context.setHangingWidth(visible(c, style, font, master, context.getStart(),
                                List.of(new Part(context.getStart(), 0)), context.getEnd(), width,
                                context.edgeAfterText()).hanging());
                    }
                    return;
                }
            }
        }

        // check if we may wrap: a forced line break with no text before it (e.g. <br>) always ends the line,
        // even if the line already overflows (#491)
        if (whitespace == IdentValue.PRE ||
            context.isNeedsNewLine() && (context.getWidth() <= avail || context.getEnd() == context.getStart() + 1)) {
            return;
        }

        context.setEndsOnNL(false);
        // The line does not end at the new line: the spaces before it are no longer at its end
        context.setHangingWidth(0);

        boolean tryToBreakAnywhere = style.getWordBreak() == IdentValue.BREAK_ALL;

        doBreakText(c, context, avail, style, tryToBreakAnywhere, fullLineWidth, continuation);
    }

    /**
     * A text which may not break ends where the text glued to it starts: if the two do not fit, the line does not take
     * the text unless it is empty (see {@link org.xhtmlrenderer.layout.InlineBoxing}), and the text starts the next one.
     * The same holds for a text with nothing glued to it which does not fit by itself (#772).
     */
    private static void checkGluedWidthFits(LineBreakContext context, int width, int avail, int widthAfter) {
        if (width + widthAfter > avail) {
            context.setNeedsNewLine(true);
            context.setUnbreakable(true);
        }
    }

    /**
     * The width of a line which ends at {@code end}, without the spaces at its end which do not count there. Where the
     * spaces collapse, spaces, tabs and U+1680 disappear (CSS Text 3, § 4.1.2). Other spaces hang (§ 4.1.3), unless a
     * border or padding follows them ({@code edgeAfter}, § 8.2).
     * <p>
     * The line is {@code width} wide with the spaces, and made of {@code parts}. The text without the spaces adds up
     * the parts before it and the start of the part it ends in, as the line does. Each measured text rounds its width
     * up, so the text measured whole, or its width less that of the spaces, may differ.
     */
    private static Visible visible(LayoutContext c, CalculatedStyle style, FSFont font, String master, int start,
                                   List<Part> parts, int end, int width, boolean edgeAfter) {
        boolean collapses = collapsesSpaces(style);
        int collapsedEnd = collapses ? collapsedEnd(master, start, end) : end;
        int visibleEnd = visibleEnd(master, start, end, collapses, edgeAfter);
        if (visibleEnd == end) {
            return new Visible(width);
        }
        int visibleWidth = partsWidthUpTo(c, style, font, master, parts, visibleEnd);
        // The collapsible spaces are removed from the line, and its text measured again whole (InlineText.trimTrailingSpace)
        int trimmedWidth = collapsedEnd == end ? width : TextUtil.textWidth(c, style, font, master.substring(start, collapsedEnd));
        if (visibleEnd == collapsedEnd) {
            // The line ends here only if its text measured again whole fits too
            return new Visible(visibleWidth, 0, trimmedWidth);
        }
        // The hanging spaces are counted from that width: the line less them is then as wide as its text by its parts
        return new Visible(visibleWidth, Math.max(0, trimmedWidth - visibleWidth), visibleWidth);
    }

    /** The width of the line up to {@code end}: the parts before the one {@code end} is in, and the start of that one. */
    private static int partsWidthUpTo(LayoutContext c, CalculatedStyle style, FSFont font, String master, List<Part> parts, int end) {
        int i = parts.size() - 1;
        while (i > 0 && parts.get(i).start() > end) {
            i--;
        }
        Part part = parts.get(i);
        return part.widthBefore() + TextUtil.textWidth(c, style, font, master.substring(part.start(), end));
    }

    /** A part of a line between two break points: where it starts, and the width of the parts before it. */
    private record Part(int start, int widthBefore) {
    }

    /**
     * The width of a line without the spaces at its end which do not count, the width of the space separators among
     * them which hang (these stay on the line, but do not count for its alignment either), and the width of the line
     * where it ends here: its text measured again whole where the spaces at its end are removed.
     */
    private record Visible(int width, int hanging, int trimmedWidth) {
        private Visible(int width) {
            this(width, 0, width);
        }

        /** The width which decides whether the line may end here. */
        int endWidth() {
            return Math.max(width, trimmedWidth);
        }
    }

    public static BreakPointsProvider getBreakPointsProvider(String text, LayoutContext c, Element element, CalculatedStyle style) {
        return c.getSharedContext().getLineBreakingStrategy().getBreakPointsProvider(text, getLanguage(c, element), style);
    }

    public static BreakPointsProvider getBreakPointsProvider(String text, LayoutContext c, Text textNode, CalculatedStyle style) {
        return getBreakPointsProvider(text, 0, c, textNode, style);
    }

    /** The break points of {@code text} from {@code start} on, at offsets from {@code start}. */
    public static BreakPointsProvider getBreakPointsProvider(String text, int start, LayoutContext c, Text textNode, CalculatedStyle style) {
        return c.getSharedContext().getLineBreakingStrategy().getBreakPointsProvider(text, start, getLanguage(c, textNode), style);
    }

    /**
     * The width of {@code text} from {@code start} on, measured whole, or the width of a prefix of it wider than
     * {@code avail}: prefixes of 64, 128, 256 characters and so on are measured until one is wider or is the whole text.
     * Breaking a long text into lines measures it from the start of each line, so measuring all the rest of it each time
     * would take time quadratic in its length (#757).
     * <p>
     * A prefix wider than {@code avail} is taken to mean that the whole text is wider too: a text is no narrower than
     * its prefixes, as {@link #breakAnywhere} also assumes.
     */
    private static int widthUpTo(LayoutContext c, CalculatedStyle style, FSFont font, String text, int start, int avail) {
        int end = Math.min(text.length(), start + 64);
        while (true) {
            if (end < text.length() && Character.isHighSurrogate(text.charAt(end - 1))) {
                end++; // keep a surrogate pair whole
            }
            int width = TextUtil.textWidth(c, style, font, text.substring(start, end));
            if (width > avail || end == text.length()) {
                return width;
            }
            end = (int) Math.min(text.length(), start + 2L * (end - start));
        }
    }

    @CheckReturnValue
    private static String getLanguage(LayoutContext c, @Nullable Element element) {
        String language = element == null ? null : c.getNamespaceHandler().getLang(element);
        if (language == null || language.isEmpty()) {
            language = DEFAULT_LANGUAGE;
        }
        return language;
    }

    @CheckReturnValue
    private static String getLanguage(LayoutContext c, @Nullable Text textNode) {
        if (textNode != null) {
            Node parentNode = textNode.getParentNode();
            if (parentNode instanceof Element element) {
                return getLanguage(c, element);
            }
        }
        return DEFAULT_LANGUAGE;
    }

    /**
     * Ends the line at the last break point whose text fits {@code avail}, and gives it the width that decided it fits.
     * <p>
     * The width is the sum of the widths of the text between the break points, plus the hyphen of the break point the
     * line ends at. A text measured whole may be wider than its parts added up (rounding, kerning), and the parts are
     * what the width of a table cell is made of: recording the whole would let the line exceed the width it was laid
     * out in, and a {@code <br>} after it then make an empty line (#742).
     * <p>
     * A line which fits whole gets no hyphen, so the hyphen of a break point at the end of the text does not count. Its
     * width adds the text after the last break point, as a {@link LineBreakingStrategy} need not end with a break point
     * at the end of the text, and where that text does not fit, the line wraps at the last break point.
     * <p>
     * A line broken between any two characters ({@code word-break: break-all}, or a word {@code word-wrap: break-word}
     * breaks) is measured whole instead: its characters measured one by one, each rounded on its own, can add up to a
     * width far from the one the line is rendered with.
     * <p>
     * The end of the text is a break point only if the text glued to it ({@code continuation}) fits too.
     */
    private static void doBreakText(LayoutContext c,
            LineBreakContext context, int avail, CalculatedStyle style,
            boolean tryToBreakAnywhere, int fullLineWidth, Continuation continuation) {
        FSFont f = style.getFSFont(c);
        // The text is not copied from the start of the line: that would take time quadratic in the length of a long text
        String master = context.getMaster();
        int start = context.getStart();
        if (tryToBreakAnywhere) {
            breakAnywhere(c, context, avail, style, f, master, start, fullLineWidth, continuation);
            return;
        }
        BreakPointsProvider iterator = getBreakPointsProvider(master, start, c, context.getTextNode(), style);
        BreakPoint bp = iterator.next();
        BreakPoint lastBreakPoint = null;
        int right = -1;
        int rightWidth = 0;
        // The spaces at the end of the line are measured where the line ends, or where the line would not fit with them
        boolean rightMayHang = false;
        int rightHanging = 0;
        int previousWidth = 0;
        int previousPosition = 0;
        // The parts measured so far: a line has as many as it has break points, which the loop finds one by one
        List<Part> parts = new ArrayList<>();
        while (bp != null && bp.position() != BreakIterator.DONE) {
            int partStart = start + previousPosition;
            parts.add(new Part(partStart, previousWidth));
            String part = master.substring(partStart, start + bp.position());
            int partWidth = TextUtil.textWidth(c, style, f, part);
            // A hyphen is printed only where the line wraps, so neither the text after this break point nor a line
            // ending with the text is wider by it
            boolean printsHyphen = !bp.hyphen().isEmpty() && start + bp.position() < master.length();
            int widthWithHyphen = previousWidth + (printsHyphen ? TextUtil.textWidth(c, style, f, part + bp.hyphen()) : partWidth);
            previousWidth += partWidth;
            previousPosition = bp.position();
            boolean atEnd = start + previousPosition == master.length();
            int glued = atEnd ? continuation.width() : 0;
            // The spaces before the break disappear or hang where the line ends there. The line is no narrower without
            // them, so they need no measuring where it fits with them.
            boolean mayHang = (!atEnd || !continuation.glued()) && !printsHyphen;
            boolean fitsWithSpaces = widthWithHyphen + glued <= avail;
            if (!fitsWithSpaces) {
                Visible visible = mayHang
                        ? visible(c, style, f, master, start, parts, start + previousPosition, widthWithHyphen,
                                atEnd && context.edgeAfterText())
                        : new Visible(widthWithHyphen);
                if (visible.width() + glued > avail) break;
                if (visible.endWidth() + glued > avail) {
                    // The line may not end here, but its text up to here fits: a later break point may still fit. The
                    // first break point is never passed over: its text by its parts is its text measured whole.
                    bp = iterator.next();
                    continue;
                }
                rightHanging = visible.hanging();
            }
            right = previousPosition;
            rightWidth = widthWithHyphen;
            rightMayHang = mayHang && fitsWithSpaces;
            lastBreakPoint = bp;
            bp = iterator.next();
        }

        // Every break point fits: so does the line, if the text after the last one does
        boolean fits = false;
        int fitsWidth = 0;
        int fitsHanging = 0;
        if (bp != null && bp.position() == BreakIterator.DONE) {
            String tail = master.substring(start + previousPosition);
            fitsWidth = previousWidth + (tail.isEmpty() ? 0 : TextUtil.textWidth(c, style, f, tail));
            if (!tail.isEmpty() || parts.isEmpty()) {
                parts.add(new Part(start + previousPosition, previousWidth));
            }
            Visible visible = !continuation.glued()
                    ? visible(c, style, f, master, start, parts, master.length(), fitsWidth, context.edgeAfterText())
                    : new Visible(fitsWidth);
            fits = visible.endWidth() + continuation.width() <= avail;
            fitsHanging = visible.hanging();
        }

        // add hyphen if needed
        if (bp != null && !fits
                && right >= 0 // some break point found
                && !lastBreakPoint.hyphen().isEmpty()) {
            context.setHyphen(lastBreakPoint.hyphen());
        }

        if (fits) {
            context.setWidth(fitsWidth);
            context.setHangingWidth(fitsHanging);
            context.setEnd(context.getMaster().length());
            //It fits!
            return;
        }

        // No break point fits: the loop stopped at the first one, which ends the first word
        BreakPoint firstWordEnd = right < 0 && bp != null && bp.position() != BreakIterator.DONE ? bp : null;
        if (right > 0) {
            // wrap ends the line at the last break point which fits
            if (rightMayHang) {
                rightHanging = visible(c, style, f, master, start, parts, start + right, rightWidth,
                        start + right == master.length() && context.edgeAfterText()).hanging();
            }
            context.setHangingWidth(rightHanging);
        }
        wrap(c, context, avail, style, f, master, start, false, fullLineWidth, right, rightWidth, continuation, firstWordEnd);
    }

    /**
     * Ends a line which may break between any two characters ({@code word-break: break-all}, or a word that
     * {@code word-wrap: break-word} breaks) after the most code points that fit, measuring the line whole, as it is
     * rendered: its characters measured one by one, each rounded on its own, can add up to a width far from that.
     * <p>
     * The width grows with the prefix, so the prefix is found with a few measurements rather than one per character:
     * prefixes of 1, 2, 4, 8 code points and so on until one does not fit, then a binary search between the last two.
     * That is about two measurements per doubling of the line, each of at most twice its length, and the remaining text
     * is measured whole only when it fits. The code points of the text are counted only as far as the prefixes reach,
     * as counting all the rest of a long text for each line would take time quadratic in its length.
     * <p>
     * The spaces at the end of a prefix disappear or hang where the line ends after it (CSS Text 3, § 4.1.3), so they
     * do not count for its fit, as for a line ended at a break point.
     * <p>
     * A text which fits whole, but not with the text glued to it ({@code continuation}), is not broken: on a line
     * with something before it, it moves with that text to the next line.
     */
    private static void breakAnywhere(LayoutContext c, LineBreakContext context, int avail, CalculatedStyle style, FSFont f,
            String master, int start, int fullLineWidth, Continuation continuation) {
        int fitting = 0;
        int fittingWidth = 0;
        int fittingHanging = 0;
        int notFitting = -1;
        int probe = codePointsUpTo(master, start, 1);
        while (probe > fitting) {
            Prefix prefix = prefix(c, context, style, f, start, probe);
            if (prefix.visible().endWidth() > avail) {
                notFitting = probe;
                break;
            }
            fitting = probe;
            fittingWidth = prefix.width();
            fittingHanging = prefix.visible().hanging();
            probe = codePointsUpTo(master, start, probe * 2);
        }
        boolean wholeFits = notFitting == -1;
        if (wholeFits && (!continuation.glued() || fittingWidth + continuation.width() <= avail || avail >= fullLineWidth)) {
            context.setWidth(fitting == 0 ? TextUtil.textWidth(c, style, f, master.substring(start)) : fittingWidth);
            context.setHangingWidth(!continuation.glued() ? fittingHanging : 0);
            context.setEnd(context.getMaster().length());
            return;
        }
        while (notFitting - fitting > 1) {
            int middle = (fitting + notFitting) >>> 1;
            Prefix prefix = prefix(c, context, style, f, start, middle);
            if (prefix.visible().endWidth() <= avail) {
                fitting = middle;
                fittingWidth = prefix.width();
                fittingHanging = prefix.visible().hanging();
            } else {
                notFitting = middle;
            }
        }
        int right = fitting == 0 || wholeFits ? -1 : master.offsetByCodePoints(start, fitting) - start;
        if (right > 0) {
            context.setHangingWidth(fittingHanging);
        }
        BreakPoint firstCodePoint = new BreakPoint(master.offsetByCodePoints(start, 1) - start);
        wrap(c, context, avail, style, f, master, start, true, fullLineWidth, right, fittingWidth, continuation, firstCodePoint);
    }

    /**
     * The number of code points of {@code text} from {@code start} on, or {@code limit} if it has more, counted in time
     * in proportion to {@code limit}, not to the length of the text: {@code limit} code points take at most twice as
     * many characters.
     */
    private static int codePointsUpTo(String text, int start, int limit) {
        int end = (int) Math.min(text.length(), start + 2L * limit);
        return Math.min(limit, text.codePointCount(start, end));
    }

    /**
     * The first {@code codePoints} of the text from {@code start} on, measured whole: {@code width} with the spaces at
     * its end, and {@code visible} without those which do not count where the line ends after it, see {@link #visible}.
     * Neither gets narrower with more code points, so the line may end after the longest prefix which fits.
     */
    private static Prefix prefix(LayoutContext c, LineBreakContext context, CalculatedStyle style, FSFont f, int start, int codePoints) {
        String master = context.getMaster();
        int end = master.offsetByCodePoints(start, codePoints);
        int width = TextUtil.textWidth(c, style, f, master.substring(start, end));
        return new Prefix(width, visible(c, style, f, master, start, List.of(new Part(start, 0)), end, width,
                end == master.length() && context.edgeAfterText()));
    }

    private record Prefix(int width, Visible visible) {
    }

    /**
     * Ends a line that does not fit whole: at {@code right}, the last break point that fits (an offset from
     * {@code start}), or as the style asks.
     * <p>
     * Where no break point fits, the line holds the text up to {@code firstWordEnd}, the first break point, even if it
     * does not fit: the text after it goes to the next line. With no break point, the line holds all the text.
     */
    private static void wrap(LayoutContext c, LineBreakContext context, int avail, CalculatedStyle style, FSFont f,
            String master, int start, boolean tryToBreakAnywhere, int fullLineWidth, int right, int rightWidth,
            Continuation continuation, @Nullable BreakPoint firstWordEnd) {
        context.setNeedsNewLine(true);
        if (right <= 0 && style.getWordWrap() == IdentValue.BREAK_WORD) {
            if (!tryToBreakAnywhere) {
                doBreakText(c, context, avail, style, true, fullLineWidth, continuation);
                context.setBrokenInsideWord(!context.isUnbreakable() && !context.isFinished());
                return;
            }

            if (avail < fullLineWidth) {
                // Float reduced avail — word may fit on next full line
                // → unbreakable: InlineBoxing's getNextLineBoxDelta moves past float
                context.setEnd(master.length());
                context.setUnbreakable(true);
                context.setWidth(TextUtil.textWidth(c, style, f, context.getCalculatedSubstring()));
            } else {
                // avail IS the full line width → container genuinely too narrow
                // → force a break after one code point (browser behaviour),
                // keeping surrogate pairs intact
                int oneCodePoint = master.offsetByCodePoints(start, 1);
                context.setEnd(oneCodePoint);
                context.setWidth(TextUtil.textWidth(c, style, f, master.substring(start, oneCodePoint)));
            }
            return;
        }

        if (right > 0) { // found a place to wrap
            context.setEnd(context.getStart() + right);
            context.setWidth(rightWidth);
            return;
        }

        // unbreakable string
        if (firstWordEnd != null && firstWordEnd.position() > 0 && start + firstWordEnd.position() < master.length()) {
            context.setHyphen(firstWordEnd.hyphen());
            context.setEnd(start + firstWordEnd.position());
        } else {
            context.setEnd(master.length());
        }
        context.setUnbreakable(true);
        context.setWidth(TextUtil.textWidth(c, style, f, context.getCalculatedSubstring()));
    }

}


