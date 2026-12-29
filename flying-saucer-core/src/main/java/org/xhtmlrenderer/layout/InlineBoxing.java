/*
 * {{{ header & license
 * Copyright (c) 2004, 2005 Joshua Marinacci, Torbjoern Gannholm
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
 * }}}
 */
package org.xhtmlrenderer.layout;

import com.google.errorprone.annotations.CheckReturnValue;
import org.jspecify.annotations.Nullable;
import org.xhtmlrenderer.css.constants.CSSName;
import org.xhtmlrenderer.css.constants.IdentValue;
import org.xhtmlrenderer.css.style.CalculatedStyle;
import org.xhtmlrenderer.css.style.CalculatedStyle.Edge;
import org.xhtmlrenderer.css.style.CssContext;
import org.xhtmlrenderer.css.style.FSDerivedValue;
import org.xhtmlrenderer.css.style.derived.BorderPropertySet;
import org.xhtmlrenderer.css.style.derived.RectPropertySet;
import org.xhtmlrenderer.layout.breaker.Breaker;
import org.xhtmlrenderer.layout.breaker.Breaker.Continuation;
import org.xhtmlrenderer.render.AnonymousBlockBox;
import org.xhtmlrenderer.render.BlockBox;
import org.xhtmlrenderer.render.Box;
import org.xhtmlrenderer.render.FSFontMetrics;
import org.xhtmlrenderer.render.FloatDistances;
import org.xhtmlrenderer.render.InlineBox;
import org.xhtmlrenderer.render.InlineChild;
import org.xhtmlrenderer.render.InlineLayoutBox;
import org.xhtmlrenderer.render.InlineText;
import org.xhtmlrenderer.render.LineBox;
import org.xhtmlrenderer.render.MarkerData;
import org.xhtmlrenderer.render.StrutMetrics;
import org.xhtmlrenderer.render.TextDecoration;
import org.xhtmlrenderer.util.XRRuntimeException;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static java.util.Collections.emptyList;
import static java.util.Collections.unmodifiableList;

/**
 * This class is responsible for flowing inline content into lines.  Block
 * content which participates in an inline formatting context is also handled
 * here as well as floating and absolutely positioned content.
 */
public final class InlineBoxing {

    private static final int MAX_ITERATION_COUNT = 100000;

    private InlineBoxing() {
    }

    /** Two nowrap boxes can still break apart where their nearest common ancestor allows wrapping. */
    @CheckReturnValue
    public static boolean canBreakBetweenNowrap(LayoutContext c, Styleable previous, Styleable box) {
        return InlineBoundaryBreaks.canBreakBetweenNowrap(c, previous, box);
    }

    public static void layoutContent(LayoutContext c, BlockBox box, int initialY, int breakAtLine) {
        int maxAvailableWidth = box.getContentWidth();

        LineBox currentLine = newLine(c, initialY, box);

        InlineLayoutBox currentIB = null;
        InlineLayoutBox previousIB;

        int contentStart = 0;

        List<InlineBox> openInlineBoxes = null;

        Map<InlineBox, InlineLayoutBox> iBMap = new HashMap<>();

        if (box instanceof AnonymousBlockBox anonymousBlockBox) {
            openInlineBoxes = anonymousBlockBox.getOpenInlineBoxes();
            if (openInlineBoxes != null) {
                openInlineBoxes = new ArrayList<>(openInlineBoxes);
                currentIB = addOpenInlineBoxes(
                        c, currentLine, openInlineBoxes, maxAvailableWidth, iBMap);
            }
        }

        if (openInlineBoxes == null) {
            openInlineBoxes = new ArrayList<>();
        }

        int remainingWidth = availableWidth(c, currentLine, maxAvailableWidth);

        CalculatedStyle parentStyle = box.getStyle();
        int indent = (int) parentStyle.getFloatPropertyProportionalWidth(CSSName.TEXT_INDENT, maxAvailableWidth, c);
        LineBox indentedLine = currentLine;
        remainingWidth -= indent;
        contentStart += indent;

        MarkerData markerData = c.getCurrentMarkerData();
        if (markerData != null && box.getStyle().isListMarkerInside()) {
            remainingWidth -= markerData.getLayoutWidth();
            contentStart += markerData.getLayoutWidth();
        }
        c.setCurrentMarkerData(null);

        // Charge the left edge once, when a child, text or the closing edge commits the box to a line.
        int pendingLeftMBP = 0;
        int pendingRightMBP = 0;

        boolean hasFirstLinePEs = false;

        if (c.getFirstLinesTracker().hasStyles()) {
            box.styleText(c, c.getFirstLinesTracker().deriveAll(box.getStyle()));
            hasFirstLinePEs = true;
        }

        LineSaver lines = new LineSaver(
                c, box, parentStyle, maxAvailableWidth, breakAtLine, hasFirstLinePEs, markerData, contentStart);

        boolean needFirstLetter = c.getFirstLettersTracker().hasStyles();
        boolean zeroWidthInlineBlock = false;

        List<Styleable> inlineContent = box.getInlineContent();
        InlineBoundaryBreaks boundaryBreaks = new InlineBoundaryBreaks(c, inlineContent, maxAvailableWidth);

        for (int index = 0; index < inlineContent.size(); index++) {
            Styleable node = inlineContent.get(index);
            int segmentWidth = box.getNowrapSegmentWidth(index);
            // A hanging indent does not make the line itself wider.
            int available = currentLine == indentedLine ? remainingWidth + Math.min(0, indent) : remainingWidth;
            if (segmentWidth > 0 && currentLine.isContainsContent() && segmentWidth > available) {
                currentLine = lines.breakLine(currentLine);
                currentIB = addOpenInlineBoxes(c, currentLine, openInlineBoxes, maxAvailableWidth, iBMap);
                remainingWidth = availableWidth(c, currentLine, maxAvailableWidth);
            }
            if (node.getStyle().isInline()) {
                InlineBox iB = (InlineBox) node;
                boolean startsGlued = boundaryBreaks.startsGlued(index);

                CalculatedStyle style = iB.getStyle();
                if (iB.isStartsHere()) {
                    previousIB = currentIB;
                    currentIB = new InlineLayoutBox(c, iB.getElement(), style, maxAvailableWidth);

                    openInlineBoxes.add(iB);
                    iBMap.put(iB, currentIB);

                    if (previousIB == null) {
                        currentLine.addChildForLayout(c, currentIB);
                    } else {
                        remainingWidth -= pendingLeftMBP;
                        pendingLeftMBP = 0;
                        previousIB.addInlineChild(c, currentIB);
                    }

                    if (currentIB.getElement() != null) {
                        String name = c.getNamespaceHandler().getAnchorName(currentIB.getElement());
                        if (name != null) {
                            c.addBoxId(name, currentIB);
                        }
                        String id = c.getNamespaceHandler().getID(currentIB.getElement());
                        if (id != null) {
                            c.addBoxId(id, currentIB);
                        }
                    }

                    //To break the line well, assume we don't just want to paint padding on next line
                    pendingLeftMBP += style.getMarginBorderPadding(
                            c, maxAvailableWidth, Edge.LEFT);
                    pendingRightMBP += style.getMarginBorderPadding(
                            c, maxAvailableWidth, Edge.RIGHT);
                }

                String master = iB.isDynamicFunction() ?
                        iB.getContentFunction().getLayoutReplacementText() : iB.getText();
                Continuation continuation = master.isEmpty() ? Continuation.NONE : boundaryBreaks.gluedAfter(index, box);
                LineBreakContext lbContext = new LineBreakContext(master, iB.getTextNode(),
                        boundaryBreaks.edgeAfterText(index));
                // The rest of the word after a ::first-letter on the same line continues it
                boolean afterFirstLetter = false;

                int q = 0;
                do {
                    if (q++ > MAX_ITERATION_COUNT) {
                        throw new XRRuntimeException("Too many iterations (" + q + ") in InlineBoxing, giving up.");
                    }

                    lbContext.reset();

                    int fit = 0;
                    int endEdges = 0;
                    if (lbContext.getStart() == 0) {
                        fit += pendingLeftMBP + pendingRightMBP;
                        endEdges = pendingRightMBP;
                    }

                    boolean trimmedLeadingSpace = false;
                    if (hasTrimmableLeadingSpace(
                            currentLine, style, lbContext, zeroWidthInlineBlock)) {
                        trimmedLeadingSpace = true;
                        trimLeadingSpace(lbContext);
                    }

                    lbContext.setEndsOnNL(false);

                    zeroWidthInlineBlock = false;

                    if (lbContext.getStart() == lbContext.getLast()) {
                        break;
                    }

                    if (needFirstLetter && !lbContext.isFinished()) {
                        InlineLayoutBox firstLetter =
                                addFirstLetterBox(c, currentLine, currentIB, lbContext,
                                        maxAvailableWidth, remainingWidth);
                        remainingWidth -= firstLetter.getInlineWidth() + pendingLeftMBP
                                + firstLetter.getStyle().getMarginBorderPadding(c, maxAvailableWidth, Edge.LEFT)
                                + firstLetter.getStyle().getMarginBorderPadding(c, maxAvailableWidth, Edge.RIGHT);
                        pendingLeftMBP = 0;

                        needFirstLetter = false;
                        afterFirstLetter = true;
                    } else {
                        lbContext.saveEnd();
                        // The text glued to the text before it may not start a line (CSS Text 3, § 1.5),
                        // unless it may break anywhere where it does not fit, and white-space lets it wrap
                        boolean startsWord = (!startsGlued || lbContext.getStart() > 0) && !afterFirstLetter;
                        boolean mayStartLine = startsWord || style.getWordWrap() == IdentValue.BREAK_WORD && mayWrap(style);
                        InlineText inlineText = layoutText(
                                c, iB.getStyle(), remainingWidth - fit, maxAvailableWidth, lbContext, false, continuation, endEdges);
                        if (lbContext.isUnbreakable() && !currentLine.isContainsContent()) {
                            int delta = c.getBlockFormattingContext().getNextLineBoxDelta(c, currentLine, maxAvailableWidth);
                            if (delta > 0) {
                                currentLine.setY(currentLine.getY() + delta);
                                currentLine.calcCanvasLocation();
                                remainingWidth = availableWidth(c, currentLine, maxAvailableWidth);
                                lbContext.resetEnd();
                                continue;
                            }
                        }

                        // A word breaks inside only where the line has no other place to break (CSS Text 3, § 5.5):
                        // a word which starts after other content moves to the next line first
                        boolean movesWord = lbContext.isBrokenInsideWord() && currentLine.isContainsContent() && startsWord;
                        if ((!lbContext.isUnbreakable() || !currentLine.isContainsContent() || !mayStartLine) && !movesWord) {
                            if (iB.isDynamicFunction()) {
                                inlineText.setFunctionData(new FunctionData(
                                        iB.getContentFunction(), iB.getFunction()));
                            }
                            inlineText.setTrimmedLeadingSpace(trimmedLeadingSpace);
                            inlineText.setHangingWidth(lbContext.hangingWidth());
                            currentLine.setContainsDynamicFunction(inlineText.isDynamicFunction());
                            currentIB.addInlineChild(c, inlineText);
                            currentLine.setContainsContent(true);
                            lbContext.setStart(lbContext.getEnd());
                            remainingWidth -= inlineText.getWidth() + pendingLeftMBP;
                            pendingLeftMBP = 0;
                        } else {
                            // The text is not taken, nor the new line it ends on: the line ends where the text starts
                            lbContext.resetEnd();
                            lbContext.setEndsOnNL(false);
                        }
                    }

                    // A line does not end where the text of a box ends: a break after the last character of a box is
                    // after its margin edge (CSS Text 3, § 5.5), and the text glued to it may not start a line. The
                    // content after it ends the line where that content does not fit.
                    boolean endsWithText = lbContext.isFinished() && !lbContext.isEndsOnNL();
                    if (lbContext.isNeedsNewLine() && !endsWithText) {
                        LineBox previousLine = currentLine;
                        // The line is aligned when it is saved: it knows by then whether it ends at a new line
                        if (lbContext.isEndsOnNL()) {
                            previousLine.setEndsOnNL(true);
                        }
                        currentLine = lines.breakLine(previousLine);
                        if (previousLine.isFirstLine() && hasFirstLinePEs) {
                            lbContext.setMaster(TextUtil.transformText(iB.getText(), iB.getStyle()));
                        }
                        currentIB = addOpenInlineBoxes(
                                c, currentLine, openInlineBoxes, maxAvailableWidth, iBMap);
                        remainingWidth = availableWidth(c, currentLine, maxAvailableWidth);
                        afterFirstLetter = false;
                    }
                } while (!lbContext.isFinished());

                if (iB.isEndsHere()) {
                    int rightMBP = style.getMarginBorderPadding(
                            c, maxAvailableWidth, Edge.RIGHT);

                    pendingRightMBP -= rightMBP;
                    remainingWidth -= rightMBP + pendingLeftMBP;
                    pendingLeftMBP = 0;

                    openInlineBoxes.remove(openInlineBoxes.size() - 1);

                    if (currentIB.isPending()) {
                        currentIB.unmarkPending(c);

                        // Reset to correct value
                        currentIB.setStartsHere(iB.isStartsHere());
                    }

                    currentIB.setEndsHere(true);

                    if (currentIB.getStyle().requiresLayer()) {
                        if (!currentIB.isPending() && (currentIB.getElement() == null ||
                                currentIB.getElement() != c.getLayer().getMaster().getElement())) {
                            throw new RuntimeException("internal error");
                        }
                        if (!currentIB.isPending()) {
                            c.getLayer().setEnd(currentIB);
                            c.popLayer();
                            lines.addPendingLayer(currentIB.getContainingLayer());
                        }
                    }

                    currentIB = currentIB.getParent() instanceof LineBox ?
                            null : (InlineLayoutBox) currentIB.getParent();
                }
            } else {
                BlockBox child = (BlockBox) node;

                if (child.getStyle().isNonFlowContent()) {
                    // The static position of an absolute box is on the next line where the line already overflows
                    // and may break after the box
                    if ((child.getStyle().isAbsolute() || child.getStyle().isFixed())
                            && remainingWidth < 0 && currentLine.isContainsContent()
                            && mayWrap(child.getStyle()) && !boundaryBreaks.gluedAfter(index).glued()) {
                        currentLine = lines.breakLine(currentLine);
                        currentIB = addOpenInlineBoxes(
                                c, currentLine, openInlineBoxes, maxAvailableWidth, iBMap);
                        remainingWidth = availableWidth(c, currentLine, maxAvailableWidth);
                    }
                    remainingWidth -= processOutOfFlowContent(
                            c, currentLine, child, remainingWidth, lines);
                } else if (child.getStyle().isInlineBlock() || child.getStyle().isInlineTable()) {
                    layoutInlineBlockContent(c, box, child, initialY);

                    if (currentLine.isContainsContent() &&
                            pendingLeftMBP + child.getWidth() + boundaryBreaks.gluedAfter(index).width() > remainingWidth) {
                        currentLine = lines.breakLine(currentLine);
                        currentIB = addOpenInlineBoxes(
                                c, currentLine, openInlineBoxes, maxAvailableWidth, iBMap);
                        remainingWidth = availableWidth(c, currentLine, maxAvailableWidth);

                        child.reset(c);
                        layoutInlineBlockContent(c, box, child, initialY);
                    }

                    // As for unbreakable text, move below a float if the first atom cannot fit beside it.
                    if (segmentWidth > 0 && segmentWidth > remainingWidth && !currentLine.isContainsContent()) {
                        int delta = c.getBlockFormattingContext().getNextLineBoxDelta(c, currentLine, maxAvailableWidth);
                        if (delta > 0) {
                            currentLine.setY(currentLine.getY() + delta);
                            currentLine.calcCanvasLocation();
                            remainingWidth = availableWidth(c, currentLine, maxAvailableWidth);
                        }
                    }

                    if (currentIB == null) {
                        currentLine.addChildForLayout(c, child);
                    } else {
                        remainingWidth -= pendingLeftMBP;
                        pendingLeftMBP = 0;
                        currentIB.addInlineChild(c, child);
                    }

                    currentLine.setContainsContent(true);
                    currentLine.setContainsBlockLevelContent(true);

                    remainingWidth -= child.getWidth();

                    needFirstLetter = false;

                    if (child.getWidth() == 0) {
                        zeroWidthInlineBlock = true;
                    }
                }
            }
        }

        currentLine.trimTrailingSpace(c);
        lines.save(currentLine, true);
        MarkerData unplacedMarker = lines.markerData();
        if (currentLine.isFirstLine() && currentLine.getHeight() == 0 && unplacedMarker != null) {
            c.setCurrentMarkerData(unplacedMarker);
        }

        box.setContentWidth(maxAvailableWidth);
        box.setHeight(currentLine.getY() + currentLine.getHeight());
    }

    private static boolean isAlwaysBreak(LayoutContext c, BlockBox parent, int breakAtLine, int lineOffset) {
        if (parent.isCurrentBreakAtLineContext(c)) {
            return lineOffset == breakAtLine;
        } else {
            return breakAtLine > 0 && lineOffset == breakAtLine;
        }
    }


    private static InlineLayoutBox addFirstLetterBox(LayoutContext c, LineBox current,
            InlineLayoutBox currentIB, LineBreakContext lbContext, int maxAvailableWidth,
            int remainingWidth) {
        CalculatedStyle previous = currentIB.getStyle();

        currentIB.setStyle(c.getFirstLettersTracker().deriveAll(currentIB.getStyle()));

        InlineLayoutBox iB = new InlineLayoutBox(c, null, currentIB.getStyle(), maxAvailableWidth);
        iB.setStartsHere(true);
        iB.setEndsHere(true);

        currentIB.addInlineChild(c, iB);
        current.setContainsContent(true);

        InlineText text = layoutText(c, iB.getStyle(), remainingWidth, maxAvailableWidth, lbContext, true, Continuation.NONE, 0);
        iB.addInlineChild(c, text);
        iB.setInlineWidth(text.getWidth());

        lbContext.setStart(lbContext.getEnd());

        c.getFirstLettersTracker().clearStyles();
        currentIB.setStyle(previous);

        return iB;
    }

    private static void layoutInlineBlockContent(
            LayoutContext c, BlockBox containingBlock, BlockBox inlineBlock, int initialY) {
        inlineBlock.setContainingBlock(containingBlock);
        inlineBlock.setContainingLayer(c.getLayer());
        inlineBlock.initStaticPos(c, containingBlock, initialY);
        inlineBlock.calcCanvasLocation();
        inlineBlock.layout(c);
    }

    public static int positionHorizontally(CssContext c, Box current, int start) {
        int x = start;

        InlineLayoutBox currentIB = null;

        if (current instanceof InlineLayoutBox inlineLayoutBox) {
            currentIB = inlineLayoutBox;
            x += currentIB.getLeftMarginBorderPadding(c);
        }

        for (int i = 0; i < current.getChildCount(); i++) {
            Box b = current.getChild(i);
            if (b instanceof InlineLayoutBox iB) {
                iB.setX(x);
                x += positionHorizontally(c, iB, x);
            } else {
                b.setX(x);
                x += b.getWidth();
            }
        }

        if (currentIB != null) {
            x += currentIB.getRightMarginPaddingBorder(c);
            currentIB.setInlineWidth(x - start);
        }

        return x - start;
    }

    private static int positionHorizontally(CssContext c, InlineLayoutBox current, int start) {
        int x = start;

        x += current.getLeftMarginBorderPadding(c);

        for (int i = 0; i < current.getInlineChildCount(); i++) {
            InlineChild child = current.getInlineChild(i);
            switch (child) {
                case InlineLayoutBox iB -> {
                    iB.setX(x);
                    x += positionHorizontally(c, iB, x);
                }
                case InlineText iT -> {
                    iT.setX(x - start);
                    x += iT.getWidth();
                }
                case BlockBox b -> {
                    b.setX(x);
                    x += b.getWidth();
                }
                default -> throw new IllegalStateException("Unexpected inline child: " + child);
            }
        }

        x += current.getRightMarginPaddingBorder(c);

        current.setInlineWidth(x - start);

        return x - start;
    }

    public static StrutMetrics createDefaultStrutMetrics(LayoutContext c, Box container) {
        FSFontMetrics strutM = container.getStyle().getFSFontMetrics(c);
        InlineBoxMeasurements measurements = getInitialMeasurements(c, container, strutM);

        return new StrutMetrics(
                strutM.getAscent(), measurements.getBaseline(), strutM.getDescent());
    }

    private static void positionVertically(
            LayoutContext c, Box container, LineBox current, @Nullable MarkerData markerData) {
        if (current.getChildCount() == 0 || !current.isContainsVisibleContent()) {
            current.setHeight(0);
        } else {
            FSFontMetrics strutM = container.getStyle().getFSFontMetrics(c);
            InlineBoxMeasurements measurements = getInitialMeasurements(c, container, strutM);
            VerticalAlignContext vaContext = new VerticalAlignContext(measurements);

            List<TextDecoration> lBDecorations = calculateTextDecorations(c, container, measurements.getBaseline(), strutM);
            current.setTextDecorations(lBDecorations);

            for (int i = 0; i < current.getChildCount(); i++) {
                Box child = current.getChild(i);
                positionInlineContentVertically(c, vaContext, child);
            }

            if (markerData != null && markerData.getTextMarker() != null && markerData.getTextMarker().isEnlarged()) {
                StrutMetrics marker = markerData.getStructMetrics();
                if (marker.getAscent() > strutM.getAscent() || marker.getDescent() > strutM.getDescent()) {
                    int top = measurements.getBaseline() - (int) Math.ceil(marker.getAscent());
                    int bottom = measurements.getBaseline() + (int) Math.ceil(marker.getDescent());
                    vaContext.updateInlineTop(top);
                    vaContext.updateInlineBottom(bottom);
                    vaContext.updatePaintingTop(top);
                    vaContext.updatePaintingBottom(bottom);
                }
            }

            vaContext.alignChildren();

            current.setHeight(vaContext.getLineBoxHeight());

            int paintingTop = vaContext.getPaintingTop();
            int paintingBottom = vaContext.getPaintingBottom();

            if (vaContext.getInlineTop() < 0) {
                moveLineContents(current, -vaContext.getInlineTop());
                for (TextDecoration lBDecoration : lBDecorations) {
                    lBDecoration.setOffset(lBDecoration.getOffset() - vaContext.getInlineTop());
                }
                paintingTop -= vaContext.getInlineTop();
                paintingBottom -= vaContext.getInlineTop();
            }

            if (markerData != null) {
                StrutMetrics strutMetrics = markerData.getStructMetrics();
                strutMetrics.setBaseline(measurements.getBaseline() - vaContext.getInlineTop());
                markerData.setReferenceLine(current);
                current.setMarkerData(markerData);
            }

            current.setBaseline(measurements.getBaseline() - vaContext.getInlineTop());

            current.setPaintingTop(paintingTop);
            current.setPaintingHeight(paintingBottom - paintingTop);
        }
    }

    private static void positionInlineVertically(LayoutContext c,
            VerticalAlignContext vaContext, InlineLayoutBox iB) {
        InlineBoxMeasurements iBMeasurements = calculateInlineMeasurements(c, iB, vaContext);
        vaContext.pushMeasurements(iBMeasurements);
        positionInlineChildrenVertically(c, iB, vaContext);
        vaContext.popMeasurements();
    }

    private static void positionInlineBlockVertically(
            LayoutContext c, VerticalAlignContext vaContext, BlockBox inlineBlock) {
        int baseline = inlineBlock.calcInlineBaseline(c);
        int descent = inlineBlock.getHeight() - baseline;
        alignInlineContent(c, inlineBlock, baseline, descent, vaContext);

        vaContext.updateInlineTop(inlineBlock.getY());
        vaContext.updatePaintingTop(inlineBlock.getY());

        vaContext.updateInlineBottom(inlineBlock.getY() + inlineBlock.getHeight());
        vaContext.updatePaintingBottom(inlineBlock.getY() + inlineBlock.getHeight());
    }

    private static void moveLineContents(LineBox current, int ty) {
        for (int i = 0; i < current.getChildCount(); i++) {
            Box child = current.getChild(i);
            child.setY(child.getY() + ty);
            if (child instanceof InlineLayoutBox inlineLayoutBox) {
                moveInlineContents(inlineLayoutBox, ty);
            }
        }
    }

    private static void moveInlineContents(InlineLayoutBox box, int ty) {
        for (int i = 0; i < box.getInlineChildCount(); i++) {
            InlineChild obj = box.getInlineChild(i);
            if (obj instanceof Box childBox) {
                childBox.setY(childBox.getY() + ty);

                if (obj instanceof InlineLayoutBox inlineLayoutBox) {
                    moveInlineContents(inlineLayoutBox, ty);
                }
            }
        }
    }

    private static InlineBoxMeasurements calculateInlineMeasurements(LayoutContext c, InlineLayoutBox iB,
                                                                     VerticalAlignContext vaContext) {
        FSFontMetrics fm = iB.getStyle().getFSFontMetrics(c);

        CalculatedStyle style = iB.getStyle();
        float lineHeight = style.getLineHeight(c);

        int halfLeading = Math.round((lineHeight - iB.getStyle().getFont(c).size()) / 2);
        if (halfLeading > 0) {
            halfLeading = Math.round((lineHeight -
                    (fm.getDescent() + fm.getAscent())) / 2);
        }

        iB.setBaseline(Math.round(fm.getAscent()));

        alignInlineContent(c, iB, fm.getAscent(), fm.getDescent(), vaContext);
        List<TextDecoration> decorations = calculateTextDecorations(c, iB, iB.getBaseline(), fm);
        iB.setTextDecorations(decorations);

        RectPropertySet padding = iB.getPadding(c);
        BorderPropertySet border = iB.getBorder(c);

        int baseline = iB.getY() + iB.getBaseline();
        int inlineTop = iB.getY() - halfLeading;

        return new InlineBoxMeasurements(
                baseline,
                iB.getY(), (int) (baseline + fm.getDescent()),
                inlineTop, Math.round(inlineTop + lineHeight),
                (int) Math.floor(iB.getY() - border.top() - padding.top()),
                (int) Math.ceil(iB.getY() +
                        fm.getAscent() + fm.getDescent() +
                        border.bottom() + padding.bottom())
        );
    }

    @CheckReturnValue
    public static List<TextDecoration> calculateTextDecorations(LayoutContext c, Box box, int baseline, FSFontMetrics fm) {
        List<FSDerivedValue> idents = box.getStyle().getTextDecorations();
        if (idents == null) {
            return emptyList();
        }

        List<TextDecoration> result = new ArrayList<>(idents.size());
        if (idents.contains(IdentValue.UNDERLINE)) {
            TextDecoration decoration = calculateTextDecoration(c, box, baseline, fm);
            result.add(decoration);
        }

        if (idents.contains(IdentValue.LINE_THROUGH)) {
            TextDecoration decoration = new TextDecoration(IdentValue.LINE_THROUGH);
            decoration.setOffset(Math.round(baseline + fm.getStrikethroughOffset()));
            decoration.setThickness(Math.round(fm.getStrikethroughThickness()));
            result.add(decoration);
        }

        if (idents.contains(IdentValue.OVERLINE)) {
            TextDecoration decoration = new TextDecoration(IdentValue.OVERLINE);
            decoration.setOffset(0);
            decoration.setThickness(Math.round(fm.getUnderlineThickness()));
            result.add(decoration);
        }
        return result;
    }

    @CheckReturnValue
    private static TextDecoration calculateTextDecoration(LayoutContext c, Box box, int baseline, FSFontMetrics fm) {
        TextDecoration decoration = new TextDecoration(IdentValue.UNDERLINE);
        CalculatedStyle style = box.getStyle();

        // Get CSS properties
        IdentValue position = style.getTextUnderlinePosition();
        FSDerivedValue offsetValue = style.getTextUnderlineOffset();

        // Step 1: Determine base position (text-underline-position)
        int basePosition;
        if (position == IdentValue.UNDER) {
            // Place underline at the bottom of the em box, consistent with
            // Blink's BottomOfEmHeight. getDescent() is based on the font's
            // bounding box and can be excessively large for CJK fonts (e.g.
            // NotoSansJP). getUnderlineOffset() is derived from the font
            // descriptor's typographic descent, which accurately reflects
            // the em box bottom edge.
            float effectiveDescent = Math.min(fm.getDescent(), fm.getUnderlineOffset());
            basePosition = Math.round(baseline + effectiveDescent + 1);
        } else {
            basePosition = baseline;
        }

        // Calculate offset based on text-underline-offset
        int offset;
        if (offsetValue.isIdent() && offsetValue.asIdentValue() == IdentValue.AUTO) {
            offset = basePosition;
        } else {
            // User-specified offset: move from base position
            float offsetFloat = style.getFloatPropertyProportionalTo(CSSName.TEXT_UNDERLINE_OFFSET, 0, c);
            offset = basePosition + Math.round(offsetFloat);
        }
        if (position == IdentValue.AUTO && offsetValue.isIdent() && offsetValue.asIdentValue() == IdentValue.AUTO) {
            // JDK on Linux returns some goofy values for
            // LineMetrics.getUnderlineOffset(). Compensate by always
            // making sure underline fits inside the descender
            if (fm.getUnderlineOffset() == 0) {  // HACK, are we running under the JDK
                int maxOffset =
                    baseline + (int) fm.getDescent() - decoration.getThickness();
                if (offset > maxOffset) {
                    offset = maxOffset;
                }
            }
        }

        decoration.setOffset(offset);
        decoration.setThickness(Math.round(fm.getUnderlineThickness()));

        return decoration;
    }

    // XXX vertical-align: super/middle/sub could be improved (in particular,
    // super and sub should be sized by the measurements of our inline parent,
    // not us)
    private static void alignInlineContent(LayoutContext c, Box box,
                                           float ascent, float descent, VerticalAlignContext vaContext) {
        InlineBoxMeasurements measurements = vaContext.getParentMeasurements();

        CalculatedStyle style = box.getStyle();

        if (style.isLength(CSSName.VERTICAL_ALIGN)) {
            box.setY((int) (measurements.getBaseline() - ascent -
                    style.getFloatPropertyProportionalTo(CSSName.VERTICAL_ALIGN, style.getLineHeight(c), c)));
        } else {
            IdentValue vAlign = style.getIdent(CSSName.VERTICAL_ALIGN);

            if (vAlign == IdentValue.BASELINE) {
                box.setY(Math.round(measurements.getBaseline() - ascent));
            } else if (vAlign == IdentValue.TEXT_TOP) {
                box.setY(measurements.getTextTop());
            } else if (vAlign == IdentValue.TEXT_BOTTOM) {
                box.setY(Math.round(measurements.getTextBottom() - descent - ascent));
            } else if (vAlign == IdentValue.MIDDLE) {
                // FIXME: findbugs, loss of precision, try / (float)2
                box.setY(Math.round((float) (measurements.getBaseline() - measurements.getTextTop()) / 2
                        - (ascent + descent) / 2));
            } else if (vAlign == IdentValue.SUPER) {
                box.setY(Math.round(measurements.getBaseline() - 3*ascent/2));
            } else if (vAlign == IdentValue.SUB) {
                box.setY(Math.round(measurements.getBaseline() - ascent / 2));
            } else {
                box.setY(Math.round(measurements.getBaseline() - ascent));
            }
        }
    }

    private static InlineBoxMeasurements getInitialMeasurements(
            LayoutContext c, Box container, FSFontMetrics strutM) {
        float lineHeight = container.getStyle().getLineHeight(c);

        int halfLeading = Math.round((lineHeight -
                container.getStyle().getFont(c).size()) / 2);
        if (halfLeading > 0) {
            halfLeading = Math.round((lineHeight -
                    (strutM.getDescent() + strutM.getAscent())) / 2);
        }

        int baseline = (int) (halfLeading + strutM.getAscent());
        return new InlineBoxMeasurements(baseline,
                halfLeading, (int) (baseline + strutM.getDescent()),
                halfLeading, (int) (halfLeading + lineHeight),
                0, 0
        );
    }

    private static void positionInlineChildrenVertically(LayoutContext c, InlineLayoutBox current,
                                               VerticalAlignContext vaContext) {
        for (int i = 0; i < current.getInlineChildCount(); i++) {
            InlineChild child = current.getInlineChild(i);
            if (child instanceof Box childBox) {
                positionInlineContentVertically(c, vaContext, childBox);
            }
        }
    }

    private static void positionInlineContentVertically(LayoutContext c,
            VerticalAlignContext vaContext, Box child) {
        VerticalAlignContext vaTarget = vaContext;
        if (!child.getStyle().isLength(CSSName.VERTICAL_ALIGN)) {
            IdentValue vAlign = child.getStyle().getIdent(
                CSSName.VERTICAL_ALIGN);
            if (vAlign == IdentValue.TOP || vAlign == IdentValue.BOTTOM) {
                vaTarget = vaContext.createChild(child);
            }
        }
        if (child instanceof InlineLayoutBox iB) {
            positionInlineVertically(c, vaTarget, iB);
        } else { // any other Box class
            positionInlineBlockVertically(c, vaTarget, (BlockBox)child);
        }
    }

    /**
     * Saves the lines of a block. It counts the lines and holds what the first line needs and what waits for the end
     * of the line.
     */
    private static final class LineSaver {
        private final LayoutContext c;
        private final BlockBox box;
        private final CalculatedStyle style;
        private final int breakAtLine;
        private final boolean hasFirstLinePEs;
        private final int minimumLineHeight;
        private final int maxAvailableWidth;
        private final List<FloatLayoutResult> pendingFloats = new ArrayList<>();
        private final List<Layer> pendingInlineLayers = new ArrayList<>();
        private @Nullable MarkerData markerData;
        private int contentStart;
        private int lineOffset;

        private LineSaver(LayoutContext c, BlockBox box, CalculatedStyle style, int maxAvailableWidth, int breakAtLine,
                          boolean hasFirstLinePEs, @Nullable MarkerData markerData, int contentStart) {
            this.c = c;
            this.box = box;
            this.style = style;
            this.breakAtLine = breakAtLine;
            this.hasFirstLinePEs = hasFirstLinePEs;
            this.minimumLineHeight = (int) style.getLineHeight(c);
            this.maxAvailableWidth = maxAvailableWidth;
            this.markerData = markerData;
            this.contentStart = contentStart;
        }

        /** The floats which wait for the end of the line, because they do not fit on it. */
        private List<FloatLayoutResult> pendingFloats() {
            return unmodifiableList(pendingFloats);
        }

        /** Makes the float wait for the end of the line. */
        private void addPendingFloat(FloatLayoutResult pendingFloat) {
            pendingFloats.add(pendingFloat);
        }

        /** Makes the layer of an inline box wait for the end of the line. */
        private void addPendingLayer(Layer layer) {
            pendingInlineLayers.add(layer);
        }

        /** The list marker, until a line takes it. */
        private @Nullable MarkerData markerData() {
            return markerData;
        }

        /** Saves the line. It ends at a forced break where it ends at a new line or {@code endsBlock}. */
        private void save(LineBox line, boolean endsBlock) {
            saveLine(line, c, box, minimumLineHeight, maxAvailableWidth, pendingFloats, hasFirstLinePEs,
                    pendingInlineLayers, markerData, contentStart, isAlwaysBreak(c, box, breakAtLine, lineOffset),
                    endsBlock || line.isEndsOnNL());
        }

        /**
         * Ends the line where the content after it does not fit, and starts the next line. A collapsible space at the
         * end of the line is removed whatever the alignment (CSS Text 3, § 4.1.3).
         */
        private LineBox breakLine(LineBox line) {
            line.trimTrailingSpace(c);
            save(line, false);
            lineOffset++;
            markerData = null;
            contentStart = 0;
            return newLine(c, line, box);
        }
    }

    /** The width of the line, less the floats beside it. */
    private static int availableWidth(LayoutContext c, LineBox line, int maxAvailableWidth) {
        return maxAvailableWidth - c.getBlockFormattingContext().getFloatDistance(c, line, maxAvailableWidth);
    }

    private static void saveLine(LineBox current, LayoutContext c,
                                 BlockBox block, int minHeight,
                                 int maxAvailableWidth, List<FloatLayoutResult> pendingFloats,
                                 boolean hasFirstLinePCs, List<Layer> pendingInlineLayers,
                                 @Nullable MarkerData markerData, int contentStart, boolean alwaysBreak,
                                 boolean forcedBreak) {
        current.setContentStart(contentStart);
        current.prunePendingInlineBoxes();

        int totalLineWidth = positionHorizontally(c, current, 0);
        current.setContentWidth(totalLineWidth);
        current.findHangingWidth(c, forcedBreak);

        positionVertically(c, block, current, markerData);

        // XXX Revisit this.  Do we need this when dealing with unbreakable
        // text?  Is a line required to always have a minimum height?
        if (current.getHeight() != 0 &&
                current.getHeight() < minHeight &&
            !current.isContainsOnlyBlockLevelContent()) {
            current.setHeight(minHeight);
        }

        if (c.isPrint()) {
            current.checkPagePosition(c, alwaysBreak);
        }

        alignLine(c, current, maxAvailableWidth);

        current.calcChildLocations();

        block.addChildForLayout(c, current);

        if (!pendingInlineLayers.isEmpty()) {
            finishPendingInlineLayers(c, pendingInlineLayers);
            pendingInlineLayers.clear();
        }

        if (hasFirstLinePCs && current.isFirstLine()) {
            c.getFirstLinesTracker().clearStyles();
            block.styleText(c);
        }

        if (!pendingFloats.isEmpty()) {
            for (FloatLayoutResult layoutResult : pendingFloats) {
                LayoutUtil.layoutFloated(c, current, layoutResult.getBlock(), maxAvailableWidth, null);
                current.addNonFlowContent(layoutResult.getBlock());
            }
            pendingFloats.clear();
        }
    }

    private static void alignLine(final LayoutContext c, final LineBox current, final int maxAvailableWidth) {
        FloatDistances distances = !current.isContainsDynamicFunction() && !current.getParent().getStyle().isTextJustify() ?
                new DynamicFloatDistances(c, current, maxAvailableWidth) :
                new StaticFloatDistances(c, current, maxAvailableWidth);
        current.setFloatDistances(distances);
        current.align(false);
        if (!current.isContainsDynamicFunction() && !current.getParent().getStyle().isTextJustify()) {
            current.setFloatDistances(null);
        }
    }

    private record StaticFloatDistances(int leftFloatDistance, int rightFloatDistance) implements FloatDistances {
        private StaticFloatDistances(LayoutContext c, LineBox current, int maxAvailableWidth) {
            this(
                    c.getBlockFormattingContext().getLeftFloatDistance(c, current, maxAvailableWidth),
                    c.getBlockFormattingContext().getRightFloatDistance(c, current, maxAvailableWidth)
            );
        }
    }

    private record DynamicFloatDistances(
        LayoutContext c,
        LineBox current,
        int maxAvailableWidth
    ) implements FloatDistances {
        @Override
        public int leftFloatDistance() {
            return c.getBlockFormattingContext().getLeftFloatDistance(c, current, maxAvailableWidth);
        }

        @Override
        public int rightFloatDistance() {
            return c.getBlockFormattingContext().getRightFloatDistance(c, current, maxAvailableWidth);
        }
    }

    private static void finishPendingInlineLayers(LayoutContext c, List<Layer> layers) {
        for (Layer l : layers) {
            l.positionChildren(c);
        }
    }

    private static InlineText layoutText(LayoutContext c, CalculatedStyle style,
                                         int remainingWidth, int maxAvailableWidth,
                                         LineBreakContext lbContext, boolean needFirstLetter, Continuation continuation,
                                         int endEdges) {
        String masterText = lbContext.getMaster();
        if (needFirstLetter) {
            masterText = TextUtil.transformFirstLetterText(masterText, style);
            lbContext.setMaster(masterText);
            Breaker.breakFirstLetter(c, lbContext, remainingWidth, style);
        } else {
            Breaker.breakText(c, lbContext, remainingWidth, maxAvailableWidth, style, continuation, endEdges);
        }

        return new InlineText(lbContext.getMaster(), lbContext.getTextNode(),
                lbContext.getStart(), lbContext.getEnd(), lbContext.hyphen(),
                lbContext.getWidth());
    }

    private static int processOutOfFlowContent(
            LayoutContext c, LineBox current, BlockBox block,
            int available, LineSaver lines) {
        int result = 0;
        CalculatedStyle style = block.getStyle();
        if (style.isAbsolute() || style.isFixed()) {
            LayoutUtil.layoutAbsolute(c, current, block);
            current.addNonFlowContent(block);
        } else if (style.isFloated()) {
            FloatLayoutResult layoutResult = LayoutUtil.layoutFloated(
                    c, current, block, available, lines.pendingFloats());
            if (layoutResult.isPending()) {
                lines.addPendingFloat(layoutResult);
            } else {
                result = layoutResult.getBlock().getWidth();
                current.addNonFlowContent(layoutResult.getBlock());
            }
        } else if (style.isRunning()) {
            block.setStaticEquivalent(current);
            c.getRootLayer().addRunningBlock(block);
        }

        return result;
    }

    /** The text may wrap at its soft wrap opportunities: {@code white-space} is neither {@code nowrap} nor {@code pre}. */
    private static boolean mayWrap(CalculatedStyle style) {
        IdentValue whitespace = style.getWhitespace();
        return whitespace != IdentValue.NOWRAP && whitespace != IdentValue.PRE;
    }

    private static boolean hasTrimmableLeadingSpace(
            LineBox line, CalculatedStyle style, LineBreakContext lbContext,
            boolean zeroWidthInlineBlock) {
        if ((!line.isContainsContent() || zeroWidthInlineBlock) &&
                lbContext.getMaster().startsWith(WhitespaceStripper.SPACE, lbContext.getStart())) {
            IdentValue whitespace = style.getWhitespace();
            return whitespace == IdentValue.NORMAL
                    || whitespace == IdentValue.NOWRAP
                    || whitespace == IdentValue.PRE_LINE
                    || whitespace == IdentValue.PRE_WRAP
                    && lbContext.getStart() > 0
                    && lbContext.getMaster().length() > lbContext.getStart() - 1
                    && lbContext.getMaster().charAt(lbContext.getStart() - 1) != WhitespaceStripper.EOLC;
        }
        return false;
    }

    private static void trimLeadingSpace(LineBreakContext lbContext) {
        String master = lbContext.getMaster();
        int start = lbContext.getStart();
        while (start < master.length() && master.charAt(start) == ' ') {
            start++;
        }
        lbContext.setStart(start);
    }

    private static LineBox newLine(LayoutContext c, @Nullable LineBox previousLine, Box box) {
        int y = 0;

        if (previousLine != null) {
            y = previousLine.getY() + previousLine.getHeight();
        }

        return newLine(c, y, box);
    }

    private static LineBox newLine(LayoutContext c, int y, Box box) {
        LineBox result = new LineBox(box, box.getStyle().createAnonymousStyle(IdentValue.BLOCK));
        result.initContainingLayer(c);
        result.setY(y);
        result.calcCanvasLocation();
        return result;
    }

    @Nullable
    private static InlineLayoutBox addOpenInlineBoxes(
            LayoutContext c, LineBox line, List<InlineBox> openParents, int cbWidth,
            Map<InlineBox, InlineLayoutBox> iBMap) {
        InlineLayoutBox currentIB = null;
        InlineLayoutBox previousIB = null;

        boolean first = true;
        for (InlineBox iB : openParents) {
            currentIB = new InlineLayoutBox(
                    c, iB.getElement(), iB.getStyle(), cbWidth);

            InlineLayoutBox prev = iBMap.get(iB);
            if (prev != null) {
                currentIB.setPending(prev.isPending());
            }

            iBMap.put(iB, currentIB);

            if (first) {
                line.addChildForLayout(c, currentIB);
                first = false;
            } else {
                previousIB.addInlineChild(c, currentIB, false);
            }
            previousIB = currentIB;
        }

        return currentIB;
    }
}

