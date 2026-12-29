/*
 * {{{ header & license
 * Copyright (c) 2004, 2005 Joshua Marinacci
 * Copyright (c) 2006, 2007 Wisconsin Court System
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
package org.xhtmlrenderer.render;

import com.google.errorprone.annotations.CheckReturnValue;
import org.jspecify.annotations.Nullable;
import org.w3c.dom.Element;
import org.xhtmlrenderer.css.constants.CSSName;
import org.xhtmlrenderer.css.constants.IdentValue;
import org.xhtmlrenderer.css.newmatch.CascadedStyle;
import org.xhtmlrenderer.css.parser.FSColor;
import org.xhtmlrenderer.css.parser.FSRGBColor;
import org.xhtmlrenderer.css.style.CalculatedStyle;
import org.xhtmlrenderer.css.style.CssContext;
import org.xhtmlrenderer.layout.BoxCollector;
import org.xhtmlrenderer.layout.InlineBoxing;
import org.xhtmlrenderer.layout.InlinePaintable;
import org.xhtmlrenderer.layout.Layer;
import org.xhtmlrenderer.layout.LayoutContext;
import org.xhtmlrenderer.layout.PaintingInfo;
import org.xhtmlrenderer.util.XRRuntimeException;

import java.awt.Rectangle;
import java.awt.Shape;
import java.io.IOException;
import java.io.Writer;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import static java.lang.System.lineSeparator;
import static java.util.Collections.emptyList;
import static org.xhtmlrenderer.css.constants.CSSName.LETTER_SPACING;
import static org.xhtmlrenderer.css.constants.IdentValue.NORMAL;
import static org.xhtmlrenderer.layout.TextUtil.collapsesSpaces;
import static org.xhtmlrenderer.render.Box.Dump.RENDER;

/**
 * A line box contains a single line of text (or other inline content).  It
 * is created during layout.  It also tracks floated and absolute content
 * added while laying out the line.
 */
public class LineBox extends Box implements InlinePaintable {
    private static final float JUSTIFY_NON_SPACE_SHARE = 0.20f;
    private static final float JUSTIFY_SPACE_SHARE = 1 - JUSTIFY_NON_SPACE_SHARE;

    private boolean _endsOnNL;
    private boolean _containsContent;
    private boolean _containsBlockLevelContent;

    @Nullable
    private FloatDistances _floatDistances;

    @Nullable
    private List<TextDecoration> _textDecorations;

    private int _paintingTop;
    private int _paintingHeight;

    @Nullable
    private List<Box> _nonFlowContent;

    @Nullable
    private MarkerData _markerData;

    private boolean _containsDynamicFunction;

    private int _contentStart;

    private int _baseline;

    @Nullable
    private JustificationInfo _justificationInfo;

    /**
     * The width this line actually spans once {@code text-align: justify} has spread its
     * content, in dots. Zero unless the line was justified.
     */
    private int _justifiedContentWidth;

    /** The width of the spaces which hang at the end of the line: they do not count for its alignment. */
    private int _hangingWidth;

    /**
     * The width of the spaces after those, which hang only where they overflow the line: see
     * {@link #findHangingWidth(CssContext, boolean)}.
     */
    private int _conditionalHangingWidth;

    /** The characters of the spaces which hang at the end of the line, as justification counts them. */
    private CharCounts _hangingChars = new CharCounts();

    /** The text whose last character before the hanging spaces ends the line, or {@code null} if no text does. */
    private @Nullable InlineText _lastVisibleText;

    public LineBox(@Nullable Box parent, @Nullable CalculatedStyle style) {
        super(parent, style);
    }

    @Override
    public String dump(LayoutContext c, String indent, Dump which) {
        if (which != RENDER) {
            throw new IllegalArgumentException(String.format("Unsupported which: %s (expected: %s)", which, RENDER));
        }

        StringBuilder result = new StringBuilder(indent);
        result.append(this);
        result.append('\n');

        dumpBoxes(c, indent, getNonFlowContent(), RENDER, result);
        if (!getNonFlowContent().isEmpty()) {
            result.append('\n');
        }
        dumpBoxes(c, indent, getChildren(), RENDER, result);

        return result.toString();
    }

    @Override
    public Rectangle getMarginEdge(CssContext cssCtx, int tx, int ty) {
        Rectangle result = new Rectangle(getX(), getY(), getContentWidth(), getHeight());
        result.translate(tx, ty);
        return result;
    }

    @Override
    public void paintInline(RenderingContext c) {
        if (! getParent().getStyle().isVisible()) {
            return;
        }

        if (isContainsDynamicFunction()) {
            lookForDynamicFunctions(c);
            int totalLineWidth = InlineBoxing.positionHorizontally(c, this, 0);
            setContentWidth(totalLineWidth);
            calcChildLocations();
            align(true);
            calcPaintingInfo(c, false);
        }

        if (_textDecorations != null) {
            c.getOutputDevice().drawTextDecoration(c, this);
        }

        if (c.debugDrawLineBoxes()) {
            c.getOutputDevice().drawDebugOutline(c, this, FSRGBColor.GREEN);
        }
    }

    private void lookForDynamicFunctions(RenderingContext c) {
        if (getChildCount() > 0) {
            for (int i = 0; i < getChildCount(); i++) {
                Box b = getChild(i);
                if (b instanceof InlineLayoutBox inlineLayoutBox) {
                    inlineLayoutBox.lookForDynamicFunctions(c);
                }
            }
        }
    }

    public boolean isFirstLine() {
        Box parent = getParent();
        return parent != null && parent.getChildCount() > 0 && parent.getChild(0) == this;
    }

    public void prunePendingInlineBoxes() {
        if (getChildCount() > 0) {
            for (int i = getChildCount() - 1; i >= 0; i--) {
                Box b = getChild(i);
                if (! (b instanceof InlineLayoutBox iB)) {
                    break;
                }
                iB.prunePending();
                if (iB.isPending()) {
                    removeChild(i);
                }
            }
        }
    }

    public boolean isContainsContent() {
        return _containsContent;
    }

    public void setContainsContent(boolean containsContent) {
        _containsContent = containsContent;
    }

    public boolean isEndsOnNL() {
        return _endsOnNL;
    }

    public void setEndsOnNL(boolean endsOnNL) {
        _endsOnNL = endsOnNL;
    }

    public void align(boolean dynamic) {
        IdentValue align = getParent().getStyle().getIdent(CSSName.TEXT_ALIGN);

        int calcX = 0;

        if (align == IdentValue.LEFT || align == IdentValue.JUSTIFY) {
            int floatDistance = getFloatDistances().leftFloatDistance();
            calcX = getContentStart() + floatDistance;
            if (align == IdentValue.JUSTIFY && dynamic) {
                justify();
            }
        } else if (align == IdentValue.CENTER) {
            int leftFloatDistance = getFloatDistances().leftFloatDistance();
            int rightFloatDistance = getFloatDistances().rightFloatDistance();

            int midpoint = leftFloatDistance +
                (getParent().getContentWidth() - leftFloatDistance - rightFloatDistance) / 2;

            calcX = midpoint - (getContentWidth() - hangingWidth(availableWidth()) + getContentStart()) / 2;
        } else if (align == IdentValue.RIGHT) {
            int floatDistance = getFloatDistances().rightFloatDistance();
            calcX = getParent().getContentWidth() - floatDistance - getContentWidth() + hangingWidth(availableWidth());
        }

        if (calcX != getX()) {
            setX(calcX);
            calcCanvasLocation();
            calcChildLocations();
        }
    }

    public void justify() {
        // a line with dynamic content is justified again each time it is painted, and may no
        // longer be justifiable, so nothing may be left over from an earlier pass
        clearJustification();

        if (! isLastLineWithContent()) {
            int leftFloatDistance = getFloatDistances().leftFloatDistance();
            int rightFloatDistance = getFloatDistances().rightFloatDistance();

            int available = getParent().getContentWidth() -
                leftFloatDistance - rightFloatDistance - getContentStart();

            // The spaces which hang do not count for the width of the line (CSS Text 3, § 4.1.3)
            int width = getContentWidth() - hangingWidth(available);
            if (available > width) {
                int toAdd = available - width;

                InlineText lastText = lastText();
                // The line ends with the last character which does not hang where all of its spaces hang
                boolean allHang = hangingWidth(available) == _hangingWidth + _conditionalHangingWidth;
                CharCounts gaps = allHang && _hangingWidth + _conditionalHangingWidth > 0
                        ? countJustifiableGaps(_lastVisibleText, _hangingChars, true)
                        : countJustifiableGaps(lastText, new CharCounts(), false);

                // with a single character, or none, there is no gap to spread the space over
                if (gaps.getNonSpaceCount() == 0 && gaps.getSpaceCount() == 0) {
                    return;
                }

                JustificationInfo info;
                if (gaps.getSpaceCount() == 0) {
                    info = justificationInfo(gaps, toAdd, 1.0f, 0.0f);
                } else if (gaps.getNonSpaceCount() == 0 || !getParent().getStyle().isIdent(LETTER_SPACING, NORMAL)) {
                    info = justificationInfo(gaps, toAdd, 0.0f, 1.0f);
                } else {
                    info = justificationInfo(gaps, toAdd, JUSTIFY_NON_SPACE_SHARE, JUSTIFY_SPACE_SHARE);
                }

                adjustChildren(info, lastText);
                setJustificationInfo(info);
                _justifiedContentWidth = available;
            }
        }
    }

    private void clearJustification() {
        _justificationInfo = null;
        _justifiedContentWidth = 0;
        for (Box b : getChildren()) {
            if (b instanceof InlineLayoutBox inlineLayoutBox) {
                inlineLayoutBox.clearJustificationAdjust();
            }
        }
    }

    @Nullable
    private InlineText lastText() {
        for (Box b : getChildren().reversed()) {
            if (b instanceof InlineLayoutBox iB) {
                InlineText lastText = iB.lastText();
                if (lastText != null) {
                    return lastText;
                }
            }
        }
        return null;
    }

    private static JustificationInfo justificationInfo(CharCounts gaps, int toAdd,
                                                       float nonSpaceShare, float spaceShare) {
        float nonSpaceAdjust = gaps.getNonSpaceCount() > 0 ?
                toAdd * nonSpaceShare / gaps.getNonSpaceCount() :
                0.0f;

        float spaceAdjust = gaps.getSpaceCount() > 0 ?
                toAdd * spaceShare / gaps.getSpaceCount() :
                0.0f;

        return new JustificationInfo(nonSpaceAdjust, spaceAdjust);
    }

    private void adjustChildren(JustificationInfo info, @Nullable InlineText lastText) {
        float adjust = 0.0f;
        for (Box b : getChildren()) {
            b.setX(b.getX() + Math.round(adjust));

            if (b instanceof InlineLayoutBox inlineLayoutBox) {
                adjust += inlineLayoutBox.adjustHorizontalPosition(info, adjust, lastText);
            }
        }

        calcChildLocations();
    }

    private boolean isLastLineWithContent() {
        LineBox current = (LineBox)getNextSibling();
        if (!_endsOnNL) {
            while (current != null) {
                if (current.isContainsContent()) {
                    return false;
                } else {
                    current = (LineBox)current.getNextSibling();
                }
            }
        }
        return true;
    }

    /**
     * Counts the characters of this line that are followed by a gap to spread its extra space
     * into: all the justifiable ones but the line's final character, held by {@code lastText},
     * and but the {@code hanging} characters after it, which do not count for the width of the
     * line (CSS Text 3, § 4.1.3).
     *
     * @param beforeHanging the final character of the line is the last of {@code lastText}
     *                      before the spaces which hang
     */
    private CharCounts countJustifiableGaps(@Nullable InlineText lastText, CharCounts hanging, boolean beforeHanging) {
        CharCounts result = new CharCounts();

        for (Box b : getChildren()) {
            if (b instanceof InlineLayoutBox inlineLayoutBox) {
                inlineLayoutBox.countJustifiableChars(result);
            }
        }
        result.setSpaceCount(result.getSpaceCount() - hanging.getSpaceCount());
        result.setNonSpaceCount(result.getNonSpaceCount() - hanging.getNonSpaceCount());

        if (lastText != null && lastText.getParent().getStyle().isTextJustify()) {
            if (beforeHanging ? lastText.endsWithSpaceBeforeHanging() : lastText.endsWithSpace()) {
                result.setSpaceCount(result.getSpaceCount() - 1);
            } else {
                result.setNonSpaceCount(result.getNonSpaceCount() - 1);
            }
        }

        return result;
    }

    public FloatDistances getFloatDistances() {
        return _floatDistances;
    }

    public void setFloatDistances(@Nullable FloatDistances floatDistances) {
        _floatDistances = floatDistances;
    }

    public boolean isContainsBlockLevelContent() {
        return _containsBlockLevelContent;
    }

    public void setContainsBlockLevelContent(boolean containsBlockLevelContent) {
        _containsBlockLevelContent = containsBlockLevelContent;
    }

    @Override
    public boolean intersects(CssContext cssCtx, Shape clip) {
        return clip == null || intersectsLine(cssCtx, clip) ||
            isContainsBlockLevelContent() && intersectsInlineBlocks(cssCtx, clip);
    }

    private boolean intersectsLine(CssContext cssCtx, Shape clip) {
        Rectangle result = getPaintingClipEdge(cssCtx);
        return clip.intersects(result);
    }

    @Override
    public Rectangle getPaintingClipEdge(CssContext cssCtx) {
        Box parent = getParent();
        if (parent.getStyle().isIdent(
                CSSName.FS_TEXT_DECORATION_EXTENT, IdentValue.BLOCK) ||
                    getJustificationInfo() != null) {
            return new Rectangle(
                    getAbsX(), getAbsY() + _paintingTop,
                    parent.getAbsX() + parent.getTx() + parent.getContentWidth() - getAbsX(),
                    _paintingHeight);
        } else {
            return new Rectangle(
                    getAbsX(), getAbsY() + _paintingTop, getContentWidth(), _paintingHeight);
        }
    }

    private boolean intersectsInlineBlocks(CssContext cssCtx, Shape clip) {
        for (int i = 0; i < getChildCount(); i++) {
            Box child = getChild(i);
            if (child instanceof InlineLayoutBox inlineLayoutBox) {
                boolean possibleResult = inlineLayoutBox.intersectsInlineBlocks(cssCtx, clip);
                if (possibleResult) {
                    return true;
                }
            } else {
                BoxCollector collector = new BoxCollector();
                if (collector.intersectsAny(cssCtx, clip, child)) {
                    return true;
                }
            }
        }

        return false;
    }

    @Nullable
    @CheckReturnValue
    public List<TextDecoration> getTextDecorations() {
        return _textDecorations;
    }

    public void setTextDecorations(List<TextDecoration> textDecorations) {
        _textDecorations = textDecorations;
    }

    public int getPaintingHeight() {
        return _paintingHeight;
    }

    public void setPaintingHeight(int paintingHeight) {
        _paintingHeight = paintingHeight;
    }

    public int getPaintingTop() {
        return _paintingTop;
    }

    public void setPaintingTop(int paintingTop) {
        _paintingTop = paintingTop;
    }


    public void addAllChildren(List<Box> list, Layer layer) {
        for (int i = 0; i < getChildCount(); i++) {
            Box child = getChild(i);
            if (getContainingLayer() == layer) {
                list.add(child);
                if (child instanceof InlineLayoutBox inlineLayoutBox) {
                    inlineLayoutBox.addAllChildren(list, layer);
                }
            }
        }
    }

    @CheckReturnValue
    public List<Box> getNonFlowContent() {
        return _nonFlowContent == null ? emptyList() : _nonFlowContent;
    }

    public void addNonFlowContent(BlockBox box) {
        if (_nonFlowContent == null) {
            _nonFlowContent = new ArrayList<>();
        }

        _nonFlowContent.add(box);
    }

    @Override
    public void reset(LayoutContext c) {
        for (int i = 0; i < getNonFlowContent().size(); i++) {
            Box content = getNonFlowContent().get(i);
            content.reset(c);
        }
        if (_markerData != null) {
            _markerData.restorePreviousReferenceLine(this);
        }
        super.reset(c);
    }

    @Override
    public void calcCanvasLocation() {
        Box parent = getParent();
        if (parent == null) {
            throw new XRRuntimeException("calcCanvasLocation() called with no parent");
        }
        setAbsX(parent.getAbsX() + parent.getTx() + getX());
        setAbsY(parent.getAbsY() + parent.getTy() + getY());
    }

    @Override
    public void calcChildLocations() {
        super.calcChildLocations();

        // Update absolute boxes too.  Not necessary most of the time, but
        // it doesn't hurt (revisit this)
        for (int i = 0; i < getNonFlowContent().size(); i++) {
            Box content = getNonFlowContent().get(i);
            if (content.getStyle().isAbsolute()) {
                content.calcCanvasLocation();
                content.calcChildLocations();
            }
        }
    }

    @Nullable
    @CheckReturnValue
    public MarkerData getMarkerData() {
        return _markerData;
    }

    public void setMarkerData(MarkerData markerData) {
        _markerData = markerData;
    }

    public boolean isContainsDynamicFunction() {
        return _containsDynamicFunction;
    }

    public void setContainsDynamicFunction(boolean containsPageCounter) {
        _containsDynamicFunction |= containsPageCounter;
    }

    public int getContentStart() {
        return _contentStart;
    }

    public void setContentStart(int contentOffset) {
        _contentStart = contentOffset;
    }

    @Nullable
    @CheckReturnValue
    public InlineText findTrailingText() {
        if (getChildCount() == 0) {
            return null;
        }

        for (int offset = getChildCount() - 1; offset >= 0; offset--) {
            Box child = getChild(offset);
            if (!(child instanceof InlineLayoutBox inlineLayoutBox)) {
                return null;
            }
            InlineLayoutBox.TrailingText result = inlineLayoutBox.trailingText();
            if (result.found()) {
                return result.text();
            }
        }

        return null;
    }

    /**
     * Finds the width of the spaces which hang at the end of the line, see {@link InlineText#hangingWidth()}. In
     * {@code pre-wrap}, the spaces before a forced break, such as a new line or the end of the block, hang only where
     * they do not fit (CSS Text 3, § 4.1.3). The spaces before those hang only where all of those do.
     */
    public void findHangingWidth(CssContext c, boolean forcedBreak) {
        int unconditional = 0;
        int conditional = 0;
        boolean atConditional = forcedBreak;
        CharCounts hangingChars = new CharCounts();
        InlineText lastVisibleText = null;
        for (InlineText text : trailingTexts(c)) {
            if (!text.isOnlySpaces()) {
                lastVisibleText = text;
            }
            int width = text.hangingWidth();
            if (width == 0) {
                continue; // a text without spaces which hang, such as a new line
            }
            if (text.getParent().getStyle().isTextJustify()) {
                text.countHangingChars(hangingChars);
            }
            atConditional = atConditional && text.getParent().getStyle().getWhitespace() == IdentValue.PRE_WRAP;
            if (atConditional) {
                conditional += width;
            } else {
                unconditional += width;
            }
        }
        _hangingWidth = unconditional;
        _conditionalHangingWidth = conditional;
        _hangingChars = hangingChars;
        _lastVisibleText = lastVisibleText;
    }

    /** The width of the spaces which hang at the end of the line, where it has {@code available} for its content. */
    private int hangingWidth(int available) {
        int conditional = Math.min(_conditionalHangingWidth, Math.max(0, getContentWidth() - available));
        return conditional == _conditionalHangingWidth ? conditional + _hangingWidth : conditional;
    }

    /**
     * The texts at the end of the line, last first: the spaces at the end of the line may run across several of them.
     * They end at the first text with more than spaces, which they hold, or at other content. Where {@code c} is not
     * {@code null}, a border or padding ends them too: the spaces before it do not hang (CSS Text 3, § 4.1.3).
     */
    private List<InlineText> trailingTexts(@Nullable CssContext c) {
        List<InlineText> texts = new ArrayList<>();
        for (int offset = getChildCount() - 1; offset >= 0; offset--) {
            if (!(getChild(offset) instanceof InlineLayoutBox box) || !addTrailingTexts(box, texts, c)) {
                break;
            }
        }
        return texts;
    }

    /** Adds the texts at the end of the box to {@code texts}, last first: {@code false} where they end in the box. */
    private static boolean addTrailingTexts(InlineLayoutBox box, List<InlineText> texts, @Nullable CssContext c) {
        if (c != null && box.isEndsHere() && (box.getBorder(c).right() > 0 || box.getPadding(c).right() > 0)) {
            return false;
        }
        for (int offset = box.getInlineChildCount() - 1; offset >= 0; offset--) {
            boolean goesOn = switch (box.getInlineChild(offset)) {
                case InlineText text -> text.isEmpty() || texts.add(text) && text.isOnlySpaces();
                case InlineLayoutBox child -> addTrailingTexts(child, texts, c);
                default -> false;
            };
            if (!goesOn) {
                return false;
            }
        }
        return c == null || !box.isStartsHere() || box.getBorder(c).left() <= 0 && box.getPadding(c).left() <= 0;
    }

    /** The width for the content of the line, between the floats beside it. */
    private int availableWidth() {
        return getParent().getContentWidth() - getFloatDistances().leftFloatDistance()
                - getFloatDistances().rightFloatDistance() - getContentStart();
    }

    /**
     * Removes the collapsible spaces at the end of the line, also where they run across several texts. A border or
     * padding does not keep them.
     */
    public void trimTrailingSpace(LayoutContext c) {
        for (InlineText text : trailingTexts(null)) {
            if (!collapsesSpaces(text.getParent().getStyle())) {
                return;
            }
            text.trimTrailingSpace(c);
            if (!text.isEmpty()) {
                return;
            }
        }
    }

    @Nullable
    @CheckReturnValue
    @Override
    public Box find(CssContext cssCtx, int absX, int absY, boolean findAnonymous) {
        PaintingInfo pI = getPaintingInfo();
        if (pI !=null && ! pI.getAggregateBounds().contains(absX, absY)) {
            return null;
        }

        Box result;
        for (int i = 0; i < getChildCount(); i++) {
            Box child = getChild(i);
            result = child.find(cssCtx, absX, absY, findAnonymous);
            if (result != null) {
                return result;
            }
        }

        return null;
    }

    public int getBaseline() {
        return _baseline;
    }

    public void setBaseline(int baseline) {
        _baseline = baseline;
    }

    public boolean isContainsOnlyBlockLevelContent() {
        if (! isContainsBlockLevelContent()) {
            return false;
        }

        for (int i = 0; i < getChildCount(); i++) {
            Box b = getChild(i);
            if (! (b instanceof BlockBox)) {
                return false;
            }
        }

        return true;
    }

    @Override
    public Box getRestyleTarget() {
        return getParent();
    }

    @Override
    public void restyle(LayoutContext c) {
        Box parent = getParent();
        Element e = parent.getElement();
        if (e != null) {
            CalculatedStyle style = c.getSharedContext().getStyle(e, true);
            if (inNumberedItem(parent)) {
                // Bare text can inherit through an anonymous block or the first line.
                CalculatedStyle previous = getStyle().getParent();
                CascadedStyle firstLine = isFirstLine() && parent instanceof BlockBox block ?
                        block.getFirstLineStyle() : null;
                for (Box child : getChildren()) {
                    if (child instanceof InlineLayoutBox && child.getElement() == null) {
                        CalculatedStyle inherited = child.getStyle().getParent();
                        if (inherited == previous || parent instanceof AnonymousBlockBox &&
                                previous != null && inherited == previous.getParent()) {
                            child.setStyle(style.createAnonymousStyle(IdentValue.INLINE));
                        } else if (firstLine != null && previous != null && inherited == previous.deriveStyle(firstLine)) {
                            // Keep the first-line declarations, but inherit from the new item style.
                            child.setStyle(style.deriveStyle(firstLine).createAnonymousStyle(IdentValue.INLINE));
                        }
                    }
                }
            }
            setStyle(style.createAnonymousStyle(IdentValue.BLOCK));
        }

        restyleChildren(c);
    }

    // A resize can rebuild this line from the current block and the pre-hover
    // inline source. Keep the source and its measured widths intact.
    @Nullable
    FSColor bareTextColorOverride(CssContext c, CalculatedStyle text) {
        CalculatedStyle block = getStyle() == null ? null : getStyle().getParent();
        if (block == null || Objects.equals(text.getColor(), block.getColor()) || !inNumberedItem(getParent())) {
            return null;
        }
        // An inline-block can consume the first-line tracker before the outer text
        // joins the line. Keep any color already derived from this block.
        for (CalculatedStyle style = text.getParent(); style != null; style = style.getParent()) {
            if (style == block) {
                return null;
            }
        }
        if (text.getWhitespace() != block.getWhitespace() ||
                text.getIdent(CSSName.TEXT_TRANSFORM) != block.getIdent(CSSName.TEXT_TRANSFORM) ||
                text.getIdent(CSSName.FONT_VARIANT) != block.getIdent(CSSName.FONT_VARIANT) ||
                text.letterSpacing(c) != block.letterSpacing(c) ||
                !text.getFSFont(c).equals(block.getFSFont(c))) {
            return null;
        }
        return block.getColor();
    }

    private static boolean inNumberedItem(Box parent) {
        for (Box box = parent; box != null; box = box.getParent()) {
            if (box instanceof BlockBox block && block.getMarkerData() != null) {
                return block.getMarkerData().getTextMarker() != null;
            }
        }
        return false;
    }

    public boolean isContainsVisibleContent() {
        for (Box b : getChildren()) {
            switch (b) {
                case BlockBox ignored -> {
                    if (b.getWidth() > 0 || b.getHeight() > 0) {
                        return true;
                    }
                }
                case InlineLayoutBox inlineLayoutBox -> {
                    boolean maybeResult = inlineLayoutBox.isContainsVisibleContent();
                    if (maybeResult) {
                        return true;
                    }
                }
                default -> {
                    throw new IllegalStateException("Unexpected child type: " + b.getClass().getName());
                }
            }
        }

        return false;
    }

    @Override
    public void clearSelection(List<Box> modified) {
        for (Box b : getNonFlowContent()) {
            b.clearSelection(modified);
        }

        super.clearSelection(modified);
    }

    @Override
    public void selectAll() {
        for (Box value : getNonFlowContent()) {
            BlockBox box = (BlockBox) value;
            box.selectAll();
        }

        super.selectAll();
    }

    @Override
    public void collectText(RenderingContext c, StringBuilder buffer) throws IOException {
        for (Box b : getNonFlowContent()) {
            b.collectText(c, buffer);
        }
        if (isContainsDynamicFunction()) {
            lookForDynamicFunctions(c);
        }
        super.collectText(c, buffer);
    }

    @Override
    public void exportText(RenderingContext c, Writer writer) throws IOException {
        int baselinePos = getAbsY() + getBaseline();
        if (baselinePos >= c.getPage().getBottom() && isInDocumentFlow()) {
            exportPageBoxText(c, writer, baselinePos);
        }

        for (Box b : getNonFlowContent()) {
            b.exportText(c, writer);
        }

        if (isContainsContent()) {
            StringBuilder result = new StringBuilder();
            collectText(c, result);
            writer.write(result.toString().trim());
            writer.write(lineSeparator());
        }
    }

    @Override
    public void analyzePageBreaks(LayoutContext c, ContentLimitContainer container) {
        container.updateTop(c, getAbsY());
        container.updateBottom(c, getAbsY() + getHeight());
    }

    public void checkPagePosition(LayoutContext c, boolean alwaysBreak) {
        if (! c.isPageBreaksAllowed()) {
            return;
        }

        PageBox pageBox = c.getRootLayer().getFirstPage(c, this);
        if (pageBox != null) {
            boolean needsPageBreak =
                alwaysBreak || getAbsY() + getHeight() >= pageBox.getBottom() - c.getExtraSpaceBottom();

           if (needsPageBreak) {
               forcePageBreakBefore(c, IdentValue.ALWAYS, false);
               calcCanvasLocation();
           } else if (pageBox.getTop() + c.getExtraSpaceTop() > getAbsY()) {
               int diff = pageBox.getTop() + c.getExtraSpaceTop() - getAbsY();

               setY(getY() + diff);
               calcCanvasLocation();
           }
        }
    }

    public JustificationInfo getJustificationInfo() {
        return _justificationInfo;
    }

    public int getJustifiedContentWidth() {
        return _justifiedContentWidth;
    }

    private void setJustificationInfo(JustificationInfo justificationInfo) {
        _justificationInfo = justificationInfo;
    }
}
