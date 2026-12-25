package org.xhtmlrenderer.layout;

import com.google.errorprone.annotations.CheckReturnValue;
import org.jspecify.annotations.Nullable;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.Text;
import org.xhtmlrenderer.css.extend.ContentFunction;
import org.xhtmlrenderer.css.constants.IdentValue;
import org.xhtmlrenderer.css.style.CalculatedStyle;
import org.xhtmlrenderer.css.style.CalculatedStyle.Edge;
import org.xhtmlrenderer.layout.breaker.BreakPoint;
import org.xhtmlrenderer.layout.breaker.Breaker;
import org.xhtmlrenderer.layout.breaker.Breaker.Continuation;
import org.xhtmlrenderer.render.BlockBox;
import org.xhtmlrenderer.render.InlineBox;

import java.text.BreakIterator;
import java.util.ArrayList;
import java.util.List;

import static java.util.Objects.requireNonNull;
import static org.xhtmlrenderer.layout.TextUtil.collapsesSpaces;
import static org.xhtmlrenderer.layout.TextUtil.hangingEnd;
import static org.xhtmlrenderer.layout.TextUtil.visibleEnd;

/**
 * Finds where the text of a block runs across the boundary of two of its inline boxes with no place to break.
 * <p>
 * Line breaking ignores the boundaries of inline boxes
 * (<a href="https://www.w3.org/TR/css-text-3/#text-encoding">CSS Text 3, § 1.5</a>), so {@code aaa<span>bbb</span>}
 * breaks as the one word {@code aaabbb}, and {@code aaa&#160;<span>bbb</span>} as {@code aaa&#160;bbb}. The text of
 * a box is glued to the text before it if the line breaking strategy finds no break point between the two.
 * <p>
 * An inline-block or an inline-table ends the text before it. The text after it is glued to it only where their
 * nearest common ancestor does not let the line wrap. A box out of the flow is skipped. An empty inline box
 * contributes its edges but no break point. A text which may break between any two letters ({@code word-break: break-all})
 * is glued to nothing, unless {@code white-space} does not let it wrap. The text after it is glued to it only where the
 * boundary between them may not break.
 */
public final class InlineBoundaryBreaks {
    private final LayoutContext c;
    private final List<Styleable> content;
    private final int cbWidth;
    private final @Nullable Lead[] leads;
    /** What comes first from each box on: see {@link #nextFrom(int)}. */
    private final @Nullable Next[] nextFrom;

    /**
     * The text of a box up to its first break point.
     *
     * @param glued no break point between this text and the text before it
     * @param width the width of the text, with the inline margin, border and padding at its ends
     * @param whole the text is all of the text of the box: the next box may continue it
     */
    private record Lead(boolean glued, int width, boolean whole) {
        private static final Lead NOT_GLUED = new Lead(false, 0, false);
    }

    public InlineBoundaryBreaks(LayoutContext c, List<Styleable> content, int cbWidth) {
        this.c = c;
        this.content = content;
        this.cbWidth = cbWidth;
        this.leads = new Lead[content.size()];
        this.nextFrom = new Next[content.size()];
    }

    /** No break point between the text of the box at {@code index} and the text before it. */
    @CheckReturnValue
    boolean startsGlued(int index) {
        return lead(index).glued();
    }

    /** A wrapper opened during lookahead. Its left edge belongs to its first glued child, or to its own text. */
    private static final class Wrapper {
        private final InlineBox box;
        private boolean counted;

        Wrapper(InlineBox box, boolean hasText) {
            this.box = box;
            counted = hasText; // lead() includes the opening text's left edge
        }
    }

    /** The content after the box at {@code index}, up to the next break point. Its edges may cancel out. */
    @CheckReturnValue
    Continuation gluedAfter(int index) {
        return gluedAfter(index, null);
    }

    /** The width of the continuation of index, skipping edges already measured before from. */
    @CheckReturnValue
    public int continuationWidth(int index, int from) {
        return gluedAfter(index, from, null).width();
    }

    Continuation gluedAfter(int index, @Nullable BlockBox container) {
        return gluedAfter(index, index + 1, container);
    }

    private Continuation gluedAfter(int index, int from, @Nullable BlockBox container) {
        int width = 0;
        boolean glued = false;
        int previous = index;
        // An absolutely positioned box has no text of its own.
        if (!(content.get(index) instanceof InlineBox)) {
            while (previous > 0 && isTransparent(content.get(previous))) {
                previous--;
            }
        }
        // Only text reserves the right edges of wrappers already open at index.
        boolean atomic = content.get(index) instanceof BlockBox && !isTransparent(content.get(index));
        List<Wrapper> wrappers = new ArrayList<>();
        for (int i = from; i < content.size(); i++) {
            Styleable child = content.get(i);
            if (!(child instanceof InlineBox box)) {
                if (isTransparent(child)) {
                    continue;
                }
                break;
            }
            boolean empty = text(box).isEmpty();
            if (!empty) {
                Lead lead = lead(i);
                if (!lead.glued()) {
                    break;
                }
                // A word can continue into a nowrap segment that also contains an inline block.
                int segment = container == null ? 0 : container.getNowrapSegmentWidth(i);
                if (segment > 0) {
                    return new Continuation(true, width + segment);
                }
                glued = true;
                width += lead.width() + uncountedLeftEdges(wrappers);
                if (!lead.whole()) {
                    break;
                }
                previous = i;
            } else if (box.isStartsHere() && box.isEndsHere() && endsInWord(previous)) {
                glued = true;
                width += emptyWidth(box) + uncountedLeftEdges(wrappers);
            }
            if (box.isStartsHere() && !box.isEndsHere()) {
                wrappers.add(new Wrapper(box, !empty));
            } else if (box.isEndsHere() && !box.isStartsHere()) {
                // Closing text includes the right edge in its lead. Empty closures do not.
                boolean countRight = wrappers.isEmpty() ? atomic : wrappers.removeLast().counted;
                if (empty && countRight && endsInWord(previous)) {
                    glued = true;
                    width += box.getStyle().getMarginBorderPadding(c, cbWidth, Edge.RIGHT);
                }
            }
        }
        return glued ? new Continuation(true, width) : Continuation.NONE;
    }

    private int uncountedLeftEdges(List<Wrapper> wrappers) {
        int width = 0;
        for (int i = wrappers.size() - 1; i >= 0; i--) {
            Wrapper wrapper = wrappers.get(i);
            if (wrapper.counted) {
                break;
            }
            wrapper.counted = true;
            width += wrapper.box.getStyle().getMarginBorderPadding(c, cbWidth, Edge.LEFT);
        }
        return width;
    }

    private int emptyWidth(InlineBox box) {
        CalculatedStyle style = box.getStyle();
        return style.getMarginBorderPadding(c, cbWidth, Edge.LEFT)
                + style.getMarginBorderPadding(c, cbWidth, Edge.RIGHT);
    }

    /** An empty box after a space that collapses or hangs does not continue the word. */
    private boolean endsInWord(int index) {
        if (!(content.get(index) instanceof InlineBox box)) {
            return !isTransparent(content.get(index));
        }
        String text = text(box);
        int end = text.length();
        if (end == 0 || text.charAt(end - 1) == WhitespaceStripper.EOLC) {
            return false;
        }
        return box.getStyle().getWhitespace() == IdentValue.PRE
                || visibleEnd(text, end - 1, end, collapsesSpaces(box.getStyle()), edgeAfterText(index)) == end;
    }

    /**
     * A border or padding follows the text of the box at {@code index} before any other content: a space separator at
     * the end of the text does not hang there (CSS Text 3, § 8.2). It is the right edge of a box which ends, or the left
     * edge of a box after the text with no content in it. Lines run left to right. A margin does not count, nor a box
     * out of the flow.
     */
    @CheckReturnValue
    boolean edgeAfterText(int index) {
        Styleable child = content.get(index);
        if (!(child instanceof InlineBox) && isTransparent(child)) {
            return nextFrom(index + 1) == Next.EDGE; // out of the flow
        }
        if (!(child instanceof InlineBox box)) {
            return false;
        }
        return box.isEndsHere() && hasEdge(box.getStyle(), Edge.RIGHT) || nextFrom(index + 1) == Next.EDGE;
    }

    /** What comes first from a box on: a border or padding, other content, or neither up to the end of the block. */
    private enum Next {
        EDGE, CONTENT, NONE
    }

    /** What the box at {@code index} adds to the search for an edge. */
    private enum Step {
        /** A right edge, or the left edge of an empty box: the search ends with an edge. */
        EDGE,
        /** Content: the search ends without an edge. */
        CONTENT,
        /** The left edge of a box with content in it: it moves with that content, so the content after it decides. */
        LEFT_EDGE,
        /** Nothing: the search goes on. */
        NONE
    }

    /**
     * What comes first from the box at {@code index} on. The boxes on the way give the answer from what comes after them,
     * so each is checked once: the answer is kept for each of them.
     */
    private Next nextFrom(int index) {
        List<Step> steps = new ArrayList<>();
        Next next = Next.NONE;
        for (int i = index; i < content.size(); i++) {
            if (nextFrom[i] != null) {
                next = nextFrom[i];
                break;
            }
            Step step = stepAt(i);
            if (step == Step.EDGE || step == Step.CONTENT) {
                next = step == Step.EDGE ? Next.EDGE : Next.CONTENT;
                nextFrom[i] = next;
                break;
            }
            steps.add(step);
        }
        for (int i = steps.size() - 1; i >= 0; i--) {
            if (steps.get(i) == Step.LEFT_EDGE && next != Next.CONTENT) {
                next = Next.EDGE;
            }
            nextFrom[index + i] = next;
        }
        return next;
    }

    private Step stepAt(int index) {
        Styleable child = content.get(index);
        if (!(child instanceof InlineBox) && isTransparent(child)) {
            return Step.NONE; // out of the flow
        }
        if (!(child instanceof InlineBox box) || !disappears(box)) {
            return Step.CONTENT;
        }
        CalculatedStyle style = box.getStyle();
        if (box.isEndsHere() && (hasEdge(style, Edge.RIGHT) || box.isStartsHere() && hasEdge(style, Edge.LEFT))) {
            return Step.EDGE;
        }
        return box.isStartsHere() && hasEdge(style, Edge.LEFT) ? Step.LEFT_EDGE : Step.NONE;
    }

    private boolean hasEdge(CalculatedStyle style, Edge edge) {
        return edge == Edge.LEFT
                ? style.getBorder(c).left() > 0 || style.getPaddingRect(cbWidth, c).left() > 0
                : style.getBorder(c).right() > 0 || style.getPaddingRect(cbWidth, c).right() > 0;
    }

    /**
     * The box has no text, or only spaces which collapse or hang at the end of a line (CSS Text 3, § 4.1.2, § 4.1.3), as
     * {@link org.xhtmlrenderer.render.InlineText#isOnlySpaces()} counts them. The spaces of a text in {@code pre} stay.
     */
    private static boolean disappears(InlineBox box) {
        String text = text(box);
        return text.isEmpty() || box.getStyle().getWhitespace() != IdentValue.PRE && hangingEnd(text, 0, text.length()) == 0;
    }

    private Lead lead(int index) {
        Lead lead = leads[index];
        if (lead == null) {
            lead = calcLead(index);
            leads[index] = lead;
        }
        return lead;
    }

    private Lead calcLead(int index) {
        if (!(content.get(index) instanceof InlineBox box) || text(box).isEmpty() || breaksAnywhere(box.getStyle())) {
            return Lead.NOT_GLUED;
        }
        Styleable previousContent = previousContent(index);
        if (previousContent instanceof BlockBox atomic) {
            return mayBreakAfter(c, atomic, box) ? Lead.NOT_GLUED : lead(index, box, firstBreakPoint(box));
        }
        if (!(previousContent instanceof InlineBox previous)) {
            return Lead.NOT_GLUED;
        }

        String before = text(previous);
        if (before.charAt(before.length() - 1) == WhitespaceStripper.EOLC) {
            return Lead.NOT_GLUED; // a forced line break ends the text before
        }
        if (breaksAnywhere(previous.getStyle())) {
            // The text before may break after its last letter, where white-space lets the line wrap there
            return mayBreakBetween(c, previous, box, before) ? Lead.NOT_GLUED : lead(index, box, firstBreakPoint(box));
        }
        int end = firstBreak(c, previous, box, before);
        return end == 0 ? Lead.NOT_GLUED : lead(index, box, end);
    }

    static boolean canBreakBetweenNowrap(LayoutContext c, Styleable previous, Styleable box) {
        if (previous instanceof BlockBox atomic) {
            return mayBreakAfter(c, atomic, box);
        }
        if (previous instanceof InlineBox text && box instanceof BlockBox atomic) {
            return mayBreakAfter(c, atomic, text);
        }
        if (previous instanceof InlineBox left && box instanceof InlineBox right) {
            String before = text(left);
            return !before.isEmpty() && !text(right).isEmpty() && firstBreak(c, left, right, before) == 0;
        }
        return false;
    }

    /** The first break point in the second box, or zero if the boundary itself permits a break. */
    private static int firstBreak(LayoutContext c, InlineBox previous, InlineBox box, String before) {
        String text = text(box);
        String joined = before + text;
        var iterator = Breaker.getBreakPointsProvider(joined, c, box.getElement(), box.getStyle());
        BreakPoint bp = iterator.next();
        while (bp.position() != BreakIterator.DONE && bp.position() < before.length()) {
            bp = iterator.next();
        }
        if (bp.position() == before.length()) {
            if (mayBreakBetween(c, previous, box, before)) {
                return 0;
            }
            bp = iterator.next();
        }

        return bp.position() == BreakIterator.DONE ? text.length() : bp.position() - before.length();
    }

    /** The first break point in the text of the box, after its first character. */
    private int firstBreakPoint(InlineBox box) {
        String text = text(box);
        var iterator = Breaker.getBreakPointsProvider(text, c, box.getElement(), box.getStyle());
        BreakPoint bp = iterator.next();
        while (bp.position() == 0) {
            bp = iterator.next();
        }
        return bp.position() == BreakIterator.DONE ? text.length() : bp.position();
    }

    /** The text of the box at {@code index} up to {@code breakPoint}, glued to the content before it. */
    private Lead lead(int index, InlineBox box, int breakPoint) {
        CalculatedStyle style = box.getStyle();
        String text = text(box);
        int end = isUnbreakable(style) ? text.length() : breakPoint;
        int newLine = text.indexOf(WhitespaceStripper.EOLC);
        if (newLine >= 0 && newLine < end) {
            end = newLine;
        }
        // A space before a break point disappears or hangs at the end of a line, as the Breaker counts it: a preserved
        // space in pre stays, and a space before a right border or padding does not hang
        boolean edgeAfter = end == text.length() && edgeAfterText(index);
        String lead = style.getWhitespace() == IdentValue.PRE ? text.substring(0, end)
                : text.substring(0, visibleEnd(text, 0, end, collapsesSpaces(style), edgeAfter));
        if (lead.isEmpty()) {
            return Lead.NOT_GLUED;
        }

        boolean whole = end == text.length();
        int width = textWidth(style, lead);
        if (box.isStartsHere()) {
            width += style.getMarginBorderPadding(c, cbWidth, Edge.LEFT);
        }
        if (whole && box.isEndsHere()) {
            width += style.getMarginBorderPadding(c, cbWidth, Edge.RIGHT);
        }
        return new Lead(true, width, whole);
    }

    /** The nearest content before the box at {@code index}: a box with text, an inline-block or an inline-table. */
    @Nullable
    private Styleable previousContent(int index) {
        for (int i = index - 1; i >= 0; i--) {
            Styleable child = content.get(i);
            if (!isTransparent(child)) {
                return child;
            }
        }
        return null;
    }

    /**
     * The nearest common ancestor of an inline-block or an inline-table and the box after it decides if the line may
     * break between them (<a href="https://www.w3.org/TR/css-text-3/#line-break-details">CSS Text 3, § 5.5</a>).
     */
    private static boolean mayBreakAfter(LayoutContext c, BlockBox atomic, Styleable box) {
        Element ancestor = commonAncestor(atomic.getElement(), box instanceof InlineBox text ? owner(text) : box.getElement());
        if (ancestor == null) {
            return box instanceof InlineBox text && !isUnbreakable(text.getStyle());
        }
        return !isUnbreakable(c.getSharedContext().getStyle(ancestor));
    }

    /** A box which is not a place to break and has no text: out of the flow, or an inline box with no text. */
    private boolean isTransparent(Styleable child) {
        if (child instanceof InlineBox box) {
            return text(box).isEmpty();
        }
        return requireNonNull(child.getStyle()).isNonFlowContent();
    }

    private int textWidth(CalculatedStyle style, String text) {
        return text.isEmpty() ? 0 : TextUtil.textWidth(c, style, style.getFSFont(c), text);
    }

    private static String text(InlineBox box) {
        return box.getContentFunction() instanceof ContentFunction function ? function.getLayoutReplacementText() : box.getText();
    }

    /**
     * The break point between two boxes is a place to break only where the boxes may wrap
     * (<a href="https://www.w3.org/TR/css-text-3/#line-break-details">CSS Text 3, § 5.5</a>). The box which holds a
     * space that disappears at the break decides alone. After any other character, such as a hyphen, an em space or a
     * preserved space, the nearest common ancestor of the two boxes decides.
     */
    private static boolean mayBreakBetween(LayoutContext c, InlineBox previous, InlineBox box, String before) {
        char last = before.charAt(before.length() - 1);
        if ((last == ' ' || last == '\t') && collapsesSpaces(previous.getStyle())) {
            return !isUnbreakable(previous.getStyle());
        }
        if (inSamePseudoElement(previous, box)) {
            return !isUnbreakable(previous.getStyle());
        }
        Element ancestor = commonAncestor(owner(previous), owner(box));
        if (ancestor == null) {
            return !isUnbreakable(previous.getStyle()) && !isUnbreakable(box.getStyle());
        }
        return !isUnbreakable(c.getSharedContext().getStyle(ancestor));
    }

    /**
     * The element whose content the box is: the parent of its text, or the element of its pseudo-element. Styles are
     * shared between elements, so the elements, not the styles, tell where a box is.
     */
    @Nullable
    private static Element owner(InlineBox box) {
        Text text = box.getTextNode();
        if (text != null) {
            return text.getParentNode() instanceof Element parent ? parent : null;
        }
        return box.getElement();
    }

    /**
     * Both boxes are parts of the content of one pseudo-element, such as {@code content: "a" attr(title)}. The
     * pseudo-element holds both, so its style decides, not the style of its element.
     */
    private static boolean inSamePseudoElement(InlineBox previous, InlineBox box) {
        String pseudo = box.getPseudoElementOrClass();
        return pseudo != null && pseudo.equals(previous.getPseudoElementOrClass())
                && previous.getTextNode() == null && box.getTextNode() == null
                && previous.getElement() == box.getElement();
    }

    /** The nearest element which is or holds both elements, or {@code null} if none. */
    @Nullable
    private static Element commonAncestor(@Nullable Element first, @Nullable Element second) {
        for (Node a = first; a instanceof Element; a = a.getParentNode()) {
            for (Node b = second; b instanceof Element; b = b.getParentNode()) {
                if (a == b) {
                    return (Element) a;
                }
            }
        }
        return null;
    }

    private static boolean isUnbreakable(CalculatedStyle style) {
        IdentValue whitespace = style.getWhitespace();
        return whitespace == IdentValue.NOWRAP || whitespace == IdentValue.PRE;
    }

    /** {@code word-break: break-all} adds places to break only where {@code white-space} lets the text wrap. */
    private static boolean breaksAnywhere(CalculatedStyle style) {
        return style.getWordBreak() == IdentValue.BREAK_ALL && !isUnbreakable(style);
    }
}
