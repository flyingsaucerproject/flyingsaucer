/*
 * {{{ header & license
 * Copyright (c) 2004, 2005 Joshua Marinacci
 * Copyright (c) 2006, 2007 Wisconsin Courts System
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
import org.xhtmlrenderer.css.parser.FSRGBColor;
import org.xhtmlrenderer.css.parser.PropertyValue;
import org.xhtmlrenderer.css.sheet.PropertyDeclaration;
import org.xhtmlrenderer.css.style.CalculatedStyle;
import org.xhtmlrenderer.css.style.CssContext;
import org.xhtmlrenderer.css.style.FSDerivedValue;
import org.xhtmlrenderer.css.style.derived.BorderPropertySet;
import org.xhtmlrenderer.css.style.derived.LengthValue;
import org.xhtmlrenderer.css.style.derived.RectPropertySet;
import org.xhtmlrenderer.extend.FSImage;
import org.xhtmlrenderer.extend.ReplacedElement;
import org.xhtmlrenderer.layout.BlockBoxing;
import org.xhtmlrenderer.layout.BlockFormattingContext;
import org.xhtmlrenderer.layout.BoxBuilder;
import org.xhtmlrenderer.layout.BreakAtLineContext;
import org.xhtmlrenderer.layout.CounterFunction;
import org.xhtmlrenderer.layout.FloatManager;
import org.xhtmlrenderer.layout.InlineBoundaryBreaks;
import org.xhtmlrenderer.layout.InlineBoxing;
import org.xhtmlrenderer.layout.InlinePaintable;
import org.xhtmlrenderer.layout.Layer;
import org.xhtmlrenderer.layout.LayoutContext;
import org.xhtmlrenderer.layout.LayoutContext.CounterSnapshot;
import org.xhtmlrenderer.layout.PaintingInfo;
import org.xhtmlrenderer.layout.PersistentBFC;
import org.xhtmlrenderer.layout.Styleable;
import org.xhtmlrenderer.layout.breaker.BreakPoint;
import org.xhtmlrenderer.layout.breaker.BreakPointsProvider;
import org.xhtmlrenderer.layout.breaker.Breaker;
import org.xhtmlrenderer.newtable.TableRowBox;
import org.xhtmlrenderer.render.MarkerData.ImageMarker;
import org.xhtmlrenderer.render.MarkerData.TextMarker;

import java.awt.Component;
import java.awt.Point;
import java.awt.Rectangle;
import java.text.BreakIterator;
import java.util.Deque;
import java.util.Iterator;
import java.util.LinkedList;
import java.util.List;

import static org.w3c.dom.css.CSSPrimitiveValue.CSS_EMS;
import static org.w3c.dom.css.CSSValue.CSS_INHERIT;
import static org.xhtmlrenderer.css.constants.CSSName.DISPLAY;
import static org.xhtmlrenderer.css.constants.CSSName.FONT_SIZE;
import static org.xhtmlrenderer.css.constants.CSSName.FONT_WEIGHT;
import static org.xhtmlrenderer.css.constants.IdentValue.BOLDER;
import static org.xhtmlrenderer.css.constants.IdentValue.CIRCLE;
import static org.xhtmlrenderer.css.constants.IdentValue.DISC;
import static org.xhtmlrenderer.css.constants.IdentValue.DISCLOSURE_CLOSED;
import static org.xhtmlrenderer.css.constants.IdentValue.DISCLOSURE_OPEN;
import static org.xhtmlrenderer.css.constants.IdentValue.FONT_WEIGHT_100;
import static org.xhtmlrenderer.css.constants.IdentValue.FONT_WEIGHT_400;
import static org.xhtmlrenderer.css.constants.IdentValue.FONT_WEIGHT_700;
import static org.xhtmlrenderer.css.constants.IdentValue.FONT_WEIGHT_900;
import static org.xhtmlrenderer.css.constants.IdentValue.INHERIT;
import static org.xhtmlrenderer.css.constants.IdentValue.LIGHTER;
import static org.xhtmlrenderer.css.constants.IdentValue.NONE;
import static org.xhtmlrenderer.css.constants.IdentValue.SQUARE;
import static org.xhtmlrenderer.css.newmatch.CascadedStyle.createLayoutPropertyDeclaration;
import static org.xhtmlrenderer.css.sheet.StylesheetInfo.Origin.USER_AGENT;
import static org.xhtmlrenderer.render.BlockBox.ContentType.UNKNOWN;
import static org.xhtmlrenderer.render.Utils.appendPositioningInfo;

/**
 * A block box as defined in the CSS spec.  It also provides a base class for
 * other kinds of block content (for example table rows or cells).
 */
@SuppressWarnings("MissingCasesInEnumSwitch")
public class BlockBox extends Box implements InlinePaintable, InlineChild {

    public enum Position {
        VERTICALLY,
        HORIZONTALLY,
        BOTH
    }

    public enum ContentType {
        UNKNOWN,
        INLINE,
        BLOCK,
        EMPTY
    }

    protected static final int NO_BASELINE = Integer.MIN_VALUE;

    @Nullable
    private MarkerData _markerData;

    private int _listCounter;

    @Nullable
    private CounterSnapshot _counterSnapshot;

    @Nullable
    private PersistentBFC _persistentBFC;

    @Nullable
    private Box _staticEquivalent;

    private boolean _needPageClear;

    @Nullable
    private ReplacedElement _replacedElement;

    private ContentType _childrenContentType = UNKNOWN;

    @Nullable
    private List<Styleable> _inlineContent;

    private boolean _topMarginCalculated;
    private boolean _bottomMarginCalculated;

    @Nullable
    private MarginCollapseResult _pendingCollapseCalculation;

    private int _minWidth;
    private int _maxWidth;
    private int @Nullable [] nowrapSegments;
    private boolean _minMaxCalculated;

    private boolean _dimensionsCalculated;
    private boolean _needShrinkToFitCalculation;

    @Nullable
    private CascadedStyle _firstLineStyle;
    @Nullable
    private CascadedStyle _firstLetterStyle;

    @Nullable
    private FloatedBoxData _floatedBoxData;

    private int _childrenHeight;

    private boolean _fromCaptionedTable;

    protected BlockBox() {
        this(null, null, false);
    }

    public BlockBox(@Nullable Element element, @Nullable CalculatedStyle style, boolean anonymous) {
        super(element, style, anonymous);
    }

    public BlockBox copyOf() {
        return new BlockBox(getElement(), getStyle(), isAnonymous());
    }

    protected String getExtraBoxDescription() {
        return "";
    }

    @Override
    public String toString() {
        StringBuilder result = new StringBuilder();
        result.append(getClass().getSimpleName());
        result.append(": ");
        if (getElement() != null && !isAnonymous()) {
            result.append("<");
            result.append(getElement().getNodeName());
            String id = getElement().getAttribute("id");
            if (!id.isEmpty()) {
                result.append(" id=\"").append(id).append("\"");
            }
            result.append("> ");
        }
        if (isAnonymous()) {
            result.append("(anonymous) ");
        }
        if (getPseudoElementOrClass() != null) {
            result.append(':');
            result.append(getPseudoElementOrClass());
            result.append(' ');
        }
        result.append('(');
        result.append(getStyle().getIdent(DISPLAY));
        result.append(") ");

        if (getStyle().isRunning()) {
            result.append("(running) ");
        }

        result.append(switch (getChildrenContentType()) {
            case BLOCK -> "(B) ";
            case INLINE -> "(I) ";
            case EMPTY -> "(E) ";
            case UNKNOWN -> "";
        });

        result.append(getExtraBoxDescription());

        appendPositioningInfo(getStyle(), result);
        appendPosition(result);
        appendSize(result);
        return result.toString().trim();
    }

    @Override
    public String dump(LayoutContext c, String indent, Dump which) {
        StringBuilder result = new StringBuilder(indent);

        ensureChildren(c);

        result.append(this);

        RectPropertySet margin = getMargin(c);
        result.append(" effMargin=[").append(margin.top()).append(", ").append(margin.right())
                .append(", ").append(margin.bottom()).append(", ").append(margin.right()).append("] ");
        RectPropertySet styleMargin = getStyleMargin(c);
        result.append(" styleMargin=[").append(styleMargin.top()).append(", ").append(styleMargin.right())
                .append(", ").append(styleMargin.bottom()).append(", ").append(styleMargin.right()).append("] ");

        if (getChildrenContentType() != ContentType.EMPTY) {
            result.append('\n');
        }

        switch (getChildrenContentType()) {
            case BLOCK:
                dumpBoxes(c, indent, getChildren(), which, result);
                break;
            case INLINE:
                if (which == Dump.RENDER) {
                    dumpBoxes(c, indent, getChildren(), which, result);
                } else {
                    for (Iterator<Styleable> i = getInlineContent().iterator(); i.hasNext();) {
                        Styleable styleable = i.next();
                        if (styleable instanceof BlockBox b) {
                            result.append(b.dump(c, indent + "  ", which));
                            if (result.charAt(result.length() - 1) == '\n') {
                                result.deleteCharAt(result.length() - 1);
                            }
                        } else {
                            result.append(indent).append("  ");
                            result.append(styleable);
                        }
                        if (i.hasNext()) {
                            result.append('\n');
                        }
                    }
                }
                break;
        }

        return result.toString();
    }

    public void paintListMarker(RenderingContext c) {
        if (! getStyle().isVisible()) {
            return;
        }

        if (getStyle().isListItem()) {
            ListItemPainter.paint(c, this);
        }
    }

    @Override
    public Rectangle getPaintingClipEdge(CssContext cssCtx) {
        Rectangle result = super.getPaintingClipEdge(cssCtx);

        // HACK Don't know how wide the list marker is (or even where it is)
        // so extend the bounding box all the way over to the left edge of
        // the canvas
        if (getStyle().isListItem()) {
            int delta = result.x;
            result.x = 0;
            result.width += delta;
        }

        return result;
    }

    @Override
    public void paintInline(RenderingContext c) {
        if (! getStyle().isVisible()) {
            return;
        }

        getContainingLayer().paintAsLayer(c, this);
    }

    public boolean isInline() {
        Box parent = getParent();
        return parent instanceof LineBox || parent instanceof InlineLayoutBox;
    }

    @Nullable
    public LineBox getLineBox() {
        if (!isInline()) {
            return null;
        }
        Box b = getParent();
        while (!(b instanceof LineBox)) {
            b = b.getParent();
        }
        return (LineBox) b;
    }

    public void paintDebugOutline(RenderingContext c) {
        c.getOutputDevice().drawDebugOutline(c, this, FSRGBColor.RED);
    }

    @Nullable
    public MarkerData getMarkerData() {
        return _markerData;
    }

    @CheckReturnValue
    private MarkerData initMarkerData(LayoutContext c) {
        if (_markerData == null) {
            _markerData = createMarkerData(c);
        }
        return _markerData;
    }

    @CheckReturnValue
    private MarkerData createMarkerData(LayoutContext c) {
        StrutMetrics strutMetrics = InlineBoxing.createDefaultStrutMetrics(c, this);

        CalculatedStyle style = getStyle();
        IdentValue listStyle = style.getIdent(CSSName.LIST_STYLE_TYPE);

        String image = style.getStringProperty(CSSName.LIST_STYLE_IMAGE);
        ImageMarker imageMarker = makeImageMarker(c, strutMetrics, image);
        if (imageMarker != null) {
            return new MarkerData(strutMetrics, imageMarker, null, null);
        }
        else if (listStyle == CIRCLE || listStyle == SQUARE || listStyle == DISC) {
            return new MarkerData(strutMetrics, null, makeGlyphMarker(strutMetrics), null);
        } else if (listStyle == DISCLOSURE_OPEN || listStyle == DISCLOSURE_CLOSED) {
            return new MarkerData(strutMetrics, null, makeDisclosureMarker(strutMetrics), null);
        } else if (listStyle != NONE) {
            String text = CounterFunction.createCounterText(listStyle, getListCounter()) + ".  ";
            CalculatedStyle marker = textMarkerStyle(c);
            FSFont font = marker.getFSFont(c);
            TextMarker measured = measureMarker(c, text, font, isEnlargedMarker(c, font));
            StrutMetrics strut = measured.isEnlarged() ? markerStrut(c, marker, strutMetrics) : strutMetrics;
            return new MarkerData(strut, null, null, measured);
        } else {
            return new MarkerData(strutMetrics, null, null, null);
        }
    }

    private MarkerData.GlyphMarker makeGlyphMarker(StrutMetrics strutMetrics) {
        int diameter = (int) ((strutMetrics.getAscent() + strutMetrics.getDescent()) / 3);

        return new MarkerData.GlyphMarker(diameter, diameter * 3);
    }

    private MarkerData.GlyphMarker makeDisclosureMarker(StrutMetrics strutMetrics) {
        int size = (int) ((strutMetrics.getAscent() + strutMetrics.getDescent()) / 2);

        return new MarkerData.GlyphMarker(size, size * 2);
    }

    @Nullable
    @CheckReturnValue
    private ImageMarker makeImageMarker(
            LayoutContext c, StrutMetrics structMetrics, String image) {
        if ("none".equals(image)) {
            return null;
        }
        FSImage img = c.getUac().getImageResource(image).getImage();
        if (img == null) {
            return null;
        }
        if (img.getHeight() > structMetrics.getAscent()) {
            img = img.scale(-1, (int) structMetrics.getAscent());
        }
        return new ImageMarker(img, img.getWidth() * 2);
    }

    private static StrutMetrics markerStrut(LayoutContext c, CalculatedStyle marker, StrutMetrics item) {
        FSFontMetrics metrics = marker.getFSFontMetrics(c);
        return new StrutMetrics(metrics.getAscent(), item.getBaseline(), metrics.getDescent());
    }

    private boolean isEnlargedMarker(LayoutContext c, FSFont font) {
        // The first line may be in a smaller child paragraph. Compare with the list item itself.
        return font.getSize2D() > getStyle().getFSFont(c).getSize2D();
    }

    private static TextMarker measureMarker(LayoutContext c, String text, FSFont font, boolean enlarged) {
        int width = c.getTextRenderer().getWidth(c.getFontContext(), font, text);
        return new TextMarker(text, width, enlarged, font);
    }

    @Override
    public void restyle(LayoutContext c) {
        TextMarker marker = _markerData == null ? null : _markerData.getTextMarker();
        super.restyle(c);
        if (marker == null) {
            return;
        }

        CalculatedStyle style = textMarkerStyle(c);
        FSFont font = style.getFSFont(c);
        boolean enlarged = isEnlargedMarker(c, font);
        // An ancestor may already have changed how an inherited relative weight resolves.
        if (marker.wasMeasuredWith(font) && marker.isEnlarged() == enlarged) {
            return;
        }

        TextMarker updated = measureMarker(c, marker.getText(), font, enlarged);
        StrutMetrics old = _markerData.getStructMetrics();
        StrutMetrics item = InlineBoxing.createDefaultStrutMetrics(c, this);
        StrutMetrics strut = enlarged ? markerStrut(c, style, item) : item;
        boolean heightChanged = marker.isEnlarged() != enlarged ||
                enlarged && (strut.getAscent() != old.getAscent() || strut.getDescent() != old.getDescent());
        boolean widthChanged = getStyle().isListMarkerInside() && marker.getLayoutWidth() != updated.getLayoutWidth();
        Layer root = c.getRootLayer();
        if (root != null && (widthChanged || heightChanged)) {
            _markerData = new MarkerData(strut, null, null, updated);
            root.setRequiresLayout(true);
        } else {
            _markerData.setTextMarker(updated);
            if (c.getCanvas() instanceof Component canvas) {
                // A changed marker can extend beyond the old hover repaint bounds.
                canvas.repaint();
            }
        }
    }

    @CheckReturnValue
    CalculatedStyle textMarkerStyle(CssContext c) {
        Element element = getElement();
        if (element == null || isAnonymous() || getPseudoElementOrClass() != null) {
            return getStyle();
        }

        CascadedStyle marker = c.getCss().getPseudoElementStyle(element, "marker");
        if (marker == null) {
            return getStyle();
        }

        PropertyDeclaration size = marker.propertyByName(FONT_SIZE);
        if (size == null || size.getValue().getCssValueType() == CSS_INHERIT) {
            // Inherit the item's computed size without applying larger or smaller a second time.
            marker = CascadedStyle.createLayoutStyle(marker, new PropertyDeclaration[] {
                    new PropertyDeclaration(FONT_SIZE, new PropertyValue(CSS_EMS, 1, "1em"), false, USER_AGENT)
            });
        }
        IdentValue weight = marker.getIdent(FONT_WEIGHT);
        IdentValue item = getStyle().getIdent(FONT_WEIGHT);
        boolean relative = weight == BOLDER || weight == LIGHTER;
        if (relative || (weight == null || weight == INHERIT) && (item == BOLDER || item == LIGHTER)) {
            IdentValue absolute = itemWeight(c, element, getStyle());
            IdentValue resolved = relative ? relativeMarkerWeight(absolute, weight) : absolute;
            marker = CascadedStyle.createLayoutStyle(marker, new PropertyDeclaration[] {
                    createLayoutPropertyDeclaration(FONT_WEIGHT, resolved)
            });
        }
        return getStyle().deriveStyle(marker);
    }

    // Inherited relative keywords survive in CalculatedStyle. Apply each keyword
    // only where it was declared, including when two ancestors specify the same one.
    private static IdentValue itemWeight(CssContext c, Element element, CalculatedStyle style) {
        IdentValue weight = style.getIdent(FONT_WEIGHT);
        if (weight != BOLDER && weight != LIGHTER) {
            return weight;
        }
        CalculatedStyle parent = style.getParent();
        IdentValue inherited = parent != null && element.getParentNode() instanceof Element ancestor ?
                itemWeight(c, ancestor, parent) : FONT_WEIGHT_400;
        IdentValue declared = c.getCss().getCascadedStyle(element, false).getIdent(FONT_WEIGHT);
        return declared == BOLDER || declared == LIGHTER ? relativeMarkerWeight(inherited, declared) : inherited;
    }

    // CSS Fonts 4, relative weights for the 100-step weights supported by the parser.
    private static IdentValue relativeMarkerWeight(IdentValue parent, IdentValue weight) {
        return switch (parent.toString()) {
            case "100", "200", "300" -> weight == BOLDER ? FONT_WEIGHT_400 : FONT_WEIGHT_100;
            case "600", "bold", "700" -> weight == BOLDER ? FONT_WEIGHT_900 : FONT_WEIGHT_400;
            case "800", "900" -> weight == BOLDER ? FONT_WEIGHT_900 : FONT_WEIGHT_700;
            default -> weight == BOLDER ? FONT_WEIGHT_700 : FONT_WEIGHT_100; // normal, 400, 500
        };
    }

    @Nullable
    @CheckReturnValue
    public CounterSnapshot counterSnapshot() {
        return _counterSnapshot;
    }

    public void setCounterSnapshot(CounterSnapshot counterSnapshot) {
        _counterSnapshot = counterSnapshot;
    }

    public int getListCounter() {
        return _listCounter;
    }

    public void setListCounter(int listCounter) {
        _listCounter = listCounter;
    }

    @Nullable
    @CheckReturnValue
    public PersistentBFC getPersistentBFC() {
        return _persistentBFC;
    }

    public void setPersistentBFC(PersistentBFC persistentBFC) {
        _persistentBFC = persistentBFC;
    }

    @Nullable
    @CheckReturnValue
    public Box getStaticEquivalent() {
        return _staticEquivalent;
    }

    public void setStaticEquivalent(Box staticEquivalent) {
        _staticEquivalent = staticEquivalent;
    }

    public boolean isReplaced() {
        return _replacedElement != null;
    }

    @Override
    public void calcCanvasLocation() {
        if (isFloated()) {
            FloatManager manager = _floatedBoxData.getManager();
            if (manager != null) {
                Point offset = manager.getOffset(this);
                setAbsX(manager.getMaster().getAbsX() + getX() - offset.x);
                setAbsY(manager.getMaster().getAbsY() + getY() - offset.y);
            }
        }

        LineBox lineBox = getLineBox();
        if (lineBox == null) {
            Box parent = getParent();
            if (parent != null) {
                setAbsX(parent.getAbsX() + parent.getTx() + getX());
                setAbsY(parent.getAbsY() + parent.getTy() + getY());
            } else if (isStyled() && getStyle().isAbsFixedOrInlineBlockEquiv()) {
                Box cb = getContainingBlock();
                if (cb != null) {
                    setAbsX(cb.getAbsX() + getX());
                    setAbsY(cb.getAbsY() + getY());
                }
            }
        } else {
            setAbsX(lineBox.getAbsX() + getX());
            setAbsY(lineBox.getAbsY() + getY());
        }

        if (isReplaced()) {
            Point location = getReplacedElement().getLocation();
            if (location.x != getAbsX() || location.y != getAbsY()) {
                getReplacedElement().setLocation(getAbsX(), getAbsY());
            }
        }
    }

    public void calcInitialFloatedCanvasLocation(LayoutContext c) {
        Point offset = c.getBlockFormattingContext().getOffset();
        FloatManager manager = c.getBlockFormattingContext().getFloatManager();
        setAbsX(manager.getMaster().getAbsX() + getX() - offset.x);
        setAbsY(manager.getMaster().getAbsY() + getY() - offset.y);
    }

    @Override
    public void calcChildLocations() {
        super.calcChildLocations();

        if (_persistentBFC != null) {
            _persistentBFC.getFloatManager().calcFloatLocations();
        }
    }

    public boolean isNeedPageClear() {
        return _needPageClear;
    }

    public void setNeedPageClear(boolean needPageClear) {
        _needPageClear = needPageClear;
    }


    private void alignToStaticEquivalent() {
        if (_staticEquivalent.getAbsY() != getAbsY()) {
            setY(_staticEquivalent.getAbsY() - getAbsY());
            setAbsY(_staticEquivalent.getAbsY());
        }
    }

    public void positionAbsolute(CssContext cssCtx, Position direction) {
        CalculatedStyle style = getStyle();
        int cbContentHeight = getContainingBlock().getContentAreaEdge(0, 0, cssCtx).height;

        Rectangle boundingBox = getContainingBlock() instanceof BlockBox ?
            getContainingBlock().getPaddingEdge(0, 0, cssCtx) :
            getContainingBlock().getContentAreaEdge(0, 0, cssCtx);

        if (direction == Position.HORIZONTALLY || direction == Position.BOTH) {
            setX(0);
            if (!style.isIdent(CSSName.LEFT, IdentValue.AUTO)) {
                setX((int) style.getFloatPropertyProportionalWidth(CSSName.LEFT, getContainingBlock().getContentWidth(), cssCtx));
            } else if (!style.isIdent(CSSName.RIGHT, IdentValue.AUTO)) {
                setX(boundingBox.width -
                        (int) style.getFloatPropertyProportionalWidth(CSSName.RIGHT, getContainingBlock().getContentWidth(), cssCtx) - getWidth());
            }
            setX(getX() + boundingBox.x);
        }

        if (direction == Position.VERTICALLY || direction == Position.BOTH) {
            setY(0);
            if (!style.isIdent(CSSName.TOP, IdentValue.AUTO)) {
                setY((int) style.getFloatPropertyProportionalHeight(CSSName.TOP, cbContentHeight, cssCtx));
            } else if (!style.isIdent(CSSName.BOTTOM, IdentValue.AUTO)) {
                setY(boundingBox.height -
                        (int) style.getFloatPropertyProportionalWidth(CSSName.BOTTOM, cbContentHeight, cssCtx) - getHeight());
            }

            // Can't do this before now because our containing block
            // must be completed laid out
            int pinnedHeight = calcPinnedHeight(cssCtx);
            if (pinnedHeight != -1 && getCSSHeight(cssCtx) == -1) {
                setHeight(pinnedHeight);
                applyCSSMinMaxHeight(cssCtx);
            }

            setY(getY() + boundingBox.y);
        }

        calcCanvasLocation();

        if ((direction == Position.VERTICALLY || direction == Position.BOTH) &&
                getStyle().isTopAuto() && getStyle().isBottomAuto()) {
            alignToStaticEquivalent();
        }

        calcChildLocations();
    }

    public void positionAbsoluteOnPage(LayoutContext c) {
        if (c.isPrint() &&
                (getStyle().isForcePageBreakBefore() || isNeedPageClear())) {
            forcePageBreakBefore(c, getStyle().getIdent(CSSName.PAGE_BREAK_BEFORE), false);
            calcCanvasLocation();
            calcChildLocations();

            setNeedPageClear(false);
        }
    }

    @Nullable
    public ReplacedElement getReplacedElement() {
        return _replacedElement;
    }

    public void setReplacedElement(@Nullable ReplacedElement replacedElement) {
        _replacedElement = replacedElement;
    }

    @Override
    public void reset(LayoutContext c) {
        super.reset(c);
        setTopMarginCalculated(false);
        setBottomMarginCalculated(false);
        setDimensionsCalculated(false);
        setMinMaxCalculated(false);
        setChildrenHeight(0);
        if (isReplaced()) {
            getReplacedElement().detach(c);
            setReplacedElement(null);
        }
        if (getChildrenContentType() == UNKNOWN) {
            // A display change invalidated the source boxes as well as the lines.
            _inlineContent = null;
            nowrapSegments = null;
            removeAllChildren();
        } else if (getChildrenContentType() == ContentType.INLINE) {
            removeAllChildren();
        }

        if (isFloated()) {
            _floatedBoxData.getManager().removeFloat(this);
            _floatedBoxData.getDrawingLayer().removeFloat(this);
        }

        if (getStyle().isRunning()) {
            c.getRootLayer().removeRunningBlock(this);
        }
    }

    private int calcPinnedContentWidth(CssContext c) {
        if (! getStyle().isIdent(CSSName.LEFT, IdentValue.AUTO) &&
                ! getStyle().isIdent(CSSName.RIGHT, IdentValue.AUTO)) {
            Rectangle paddingEdge = getContainingBlock().getPaddingEdge(0, 0, c);

            int left = (int) getStyle().getFloatPropertyProportionalTo(
                    CSSName.LEFT, paddingEdge.width, c);
            int right = (int) getStyle().getFloatPropertyProportionalTo(
                    CSSName.RIGHT, paddingEdge.width, c);

            int result = paddingEdge.width - left - right - getLeftMBP() - getRightMBP();
            return Math.max(result, 0);
        }

        return -1;
    }

    private int calcPinnedHeight(CssContext c) {
        if (! getStyle().isIdent(CSSName.TOP, IdentValue.AUTO) &&
                ! getStyle().isIdent(CSSName.BOTTOM, IdentValue.AUTO)) {
            Rectangle paddingEdge = getContainingBlock().getPaddingEdge(0, 0, c);

            int top = (int) getStyle().getFloatPropertyProportionalTo(
                    CSSName.TOP, paddingEdge.height, c);
            int bottom = (int) getStyle().getFloatPropertyProportionalTo(
                    CSSName.BOTTOM, paddingEdge.height, c);


            int result = paddingEdge.height - top - bottom;
            return Math.max(result, 0);
        }

        return -1;
    }

    protected void resolveAutoMargins(
            LayoutContext c, int cssWidth,
            RectPropertySet padding, BorderPropertySet border) {
        int withoutMargins =
                (int) border.left() + (int) padding.left() +
                        cssWidth +
                        (int) padding.right() + (int) border.right();
        if (withoutMargins < getContainingBlockWidth()) {
            int available = getContainingBlockWidth() - withoutMargins;

            boolean autoLeft = getStyle().isAutoLeftMargin();
            boolean autoRight = getStyle().isAutoRightMargin();

            if (autoLeft && autoRight) {
                setMarginLeft(c, available / 2);
                setMarginRight(c, available / 2);
            } else if (autoLeft) {
                setMarginLeft(c, available);
            } else if (autoRight) {
                setMarginRight(c, available);
            }
        }
    }

    private int calcEffPageRelativeWidth(LayoutContext c) {
        int totalLeftMBP = 0;
        int totalRightMBP = 0;

        boolean usePageRelativeWidth = true;

        Box current = this;
        while (true) {
            CalculatedStyle style = current.getStyle();
            if (style.isAutoWidth() && ! style.isCanBeShrunkToFit()) {
                totalLeftMBP += current.getLeftMBP();
                totalRightMBP += current.getRightMBP();
            } else {
                usePageRelativeWidth = false;
                break;
            }

            if (current.getContainingBlock().isInitialContainingBlock()) {
                break;
            } else {
                current = current.getContainingBlock();
            }
        }

        if (usePageRelativeWidth) {
            PageBox currentPage = c.getRootLayer().getFirstPage(c, this);
            return currentPage.getContentWidth(c) - totalLeftMBP - totalRightMBP;
        } else {
            return getContainingBlockWidth() - getLeftMBP() - getRightMBP();
        }
    }

    public void calcDimensions(LayoutContext c) {
        calcDimensions(c, getCSSWidth(c));
    }

    protected void calcDimensions(LayoutContext c, int cssWidth) {
        if (! isDimensionsCalculated()) {
            CalculatedStyle style = getStyle();

            RectPropertySet padding = getPadding(c);
            BorderPropertySet border = getBorder(c);

            if (cssWidth != -1 && !isAnonymous() &&
                    (getStyle().isIdent(CSSName.MARGIN_LEFT, IdentValue.AUTO) ||
                            getStyle().isIdent(CSSName.MARGIN_RIGHT, IdentValue.AUTO)) &&
                    getStyle().isNeedAutoMarginResolution()) {
                resolveAutoMargins(c, cssWidth, padding, border);
            }

            recalculateMargin(c);
            RectPropertySet margin = getMargin(c);

            // CLEAN: cast to int
            setLeftMBP((int) margin.left() + (int) border.left() + (int) padding.left());
            setRightMBP((int) padding.right() + (int) border.right() + (int) margin.right());
            if (c.isPrint() && getStyle().isDynamicAutoWidth()) {
                setContentWidth(calcEffPageRelativeWidth(c));
            } else {
                setContentWidth(getContainingBlockWidth() - getLeftMBP() - getRightMBP());
            }
            setHeight(0);

            if (! isAnonymous() || isFromCaptionedTable() && isFloated()) {
                int pinnedContentWidth = -1;

                boolean borderBox = style.isBorderBox();

                if (cssWidth != -1) {
                    if (borderBox) {
                        setContentWidth(cssWidth - (int)border.width() - (int)padding.width());
                    } else {
                        setContentWidth(cssWidth);
                    }
                } else if (getStyle().isAbsolute() || getStyle().isFixed()) {
                    pinnedContentWidth = calcPinnedContentWidth(c);
                    if (pinnedContentWidth != -1) {
                        setContentWidth(pinnedContentWidth);
                    }
                }

                int cssHeight = getCSSHeight(c);
                if (cssHeight != -1) {
                    if (borderBox) {
                        setHeight(cssHeight - (int)padding.height() - (int)border.height());
                    } else {
                        setHeight(cssHeight);
                    }

                }

                //check if replaced
                ReplacedElement re = getReplacedElement();
                if (re == null) {
                    re = c.getReplacedElementFactory().createReplacedElement(
                            c, this, c.getUac(), cssWidth, cssHeight);
                    if (re != null){
                        re = fitReplacedElement(c, re);
                    }
                }
                if (re != null) {
                    setContentWidth(re.getIntrinsicWidth());
                    setHeight(re.getIntrinsicHeight());
                    setReplacedElement(re);
                } else if (cssWidth == -1 && pinnedContentWidth == -1 &&
                        style.isCanBeShrunkToFit()) {
                    setNeedShrinkToFitCalculation(true);
                }

                if (! isReplaced()) {
                    applyCSSMinMaxWidth(c);
                }
            }

            setDimensionsCalculated(true);
        }
    }

    private void calcClearance(LayoutContext c) {
        if (getStyle().isCleared() && ! getStyle().isFloated()) {
            c.translate(0, -getY());
            c.getBlockFormattingContext().clear(c, this);
            c.translate(0, getY());
            calcCanvasLocation();
        }
    }

    private void calcExtraPageClearance(LayoutContext c) {
        if (c.isPageBreaksAllowed() &&
                c.getExtraSpaceTop() > 0 && (getStyle().isSpecifiedAsBlock() || getStyle().isListItem())) {
            PageBox first = c.getRootLayer().getFirstPage(c, this);
            if (first != null && first.getTop() + c.getExtraSpaceTop() > getAbsY()) {
                int diff = first.getTop() + c.getExtraSpaceTop() - getAbsY();
                setY(getY() + diff);
                c.translate(0, diff);
                calcCanvasLocation();
            }
        }
    }

    private void addBoxID(LayoutContext c) {
        if (!isAnonymous()) {
            String name = c.getNamespaceHandler().getAnchorName(getElement());
            if (name != null) {
                c.addBoxId(name, this);
            }
            String id = c.getNamespaceHandler().getID(getElement());
            if (id != null) {
                c.addBoxId(id, this);
            }
        }
    }

    public void layout(LayoutContext c) {
        layout(c, 0);
    }

    public void layout(LayoutContext c, int contentStart) {
        CalculatedStyle style = getStyle();

        boolean pushedLayer = false;
        if (isRoot() || style.requiresLayer()) {
            pushedLayer = true;
            if (getLayer() == null) {
                c.pushLayer(this);
            } else {
                c.pushLayer(getLayer());
            }
        }

        if (style.isFixedBackground()) {
            c.getRootLayer().setFixedBackground(true);
        }

        calcClearance(c);

        if (isRoot() || getStyle().establishesBFC() || isMarginAreaRoot()) {
            BlockFormattingContext bfc = new BlockFormattingContext(this, c);
            c.pushBFC(bfc);
        }

        addBoxID(c);

        if (c.isPrint() && getStyle().isIdent(CSSName.FS_PAGE_SEQUENCE, IdentValue.START)) {
            c.getRootLayer().addPageSequence(this);
        }

        calcDimensions(c);
        calcShrinkToFitWidthIfNeeded(c);
        collapseMargins(c);

        calcExtraPageClearance(c);

        if (c.isPrint()) {
            if (c.getRootLayer().getPages().isEmpty()) {
                c.getRootLayer().addPage(c);
            }

            PageBox firstPage = c.getRootLayer().getFirstPage(c, this);
            if (firstPage != null && firstPage.getTop() == getAbsY() - getPageClearance()) {
                resetTopMargin(c);
            }
        }

        BorderPropertySet border = getBorder(c);
        RectPropertySet margin = getMargin(c);
        RectPropertySet padding = getPadding(c);

        // save height in case fixed height
        int originalHeight = getHeight();

        if (! isReplaced()) {
            setHeight(0);
        }

        boolean didSetMarkerData = false;
        if (getStyle().isListItem()) {
            MarkerData markerData = initMarkerData(c);
            c.setCurrentMarkerData(markerData);
            didSetMarkerData = true;
        }

        // do children's layout
        int tx = (int) margin.left() + (int) border.left() + (int) padding.left();
        int ty = (int) margin.top() + (int) border.top() + (int) padding.top();
        setTx(tx);
        setTy(ty);
        c.translate(getTx(), getTy());
        if (! isReplaced())
            layoutChildren(c, contentStart);
        else {
            setState(State.DONE);
        }
        c.translate(-getTx(), -getTy());

        setChildrenHeight(getHeight());

        if (! isReplaced()) {
            if (! isAutoHeight()) {
                int delta = originalHeight - getHeight();
                if (delta > 0 || isAllowHeightToShrink()) {
                    setHeight(originalHeight);
                }
            }

            applyCSSMinMaxHeight(c);
        }

        if (isRoot() || getStyle().establishesBFC()) {
            if (getStyle().isAutoHeight()) {
                int delta =
                        c.getBlockFormattingContext().getFloatManager().getClearDelta(
                                c, getTy() + getHeight());
                if (delta > 0) {
                    setHeight(getHeight() + delta);
                    setChildrenHeight(getChildrenHeight() + delta);
                }
            }
        }

        if (didSetMarkerData) {
            c.setCurrentMarkerData(null);
        }

        calcLayoutHeight(c, border, margin, padding);

        if (isRoot() || getStyle().establishesBFC()) {
            c.popBFC();
        }

        if (pushedLayer) {
            c.popLayer();
        }
    }

    protected boolean isAllowHeightToShrink() {
        return true;
    }

    protected int getPageClearance() {
        return 0;
    }

    protected void calcLayoutHeight(
            LayoutContext c, BorderPropertySet border,
            RectPropertySet margin, RectPropertySet padding) {
        setHeight(getHeight() + (int) margin.top() + (int) border.top() + (int) padding.top() +
            (int) padding.bottom() + (int) border.bottom() + (int) margin.bottom());
        setChildrenHeight(getChildrenHeight() + (int) margin.top() + (int) border.top() + (int) padding.top() +
            (int) padding.bottom() + (int) border.bottom() + (int) margin.bottom());
    }


    private void calcShrinkToFitWidthIfNeeded(LayoutContext c) {
        if (isNeedShrinkToFitCalculation()) {
            setContentWidth(calcShrinkToFitWidth(c) - getLeftMBP() - getRightMBP());
            applyCSSMinMaxWidth(c);
            setNeedShrinkToFitCalculation(false);
        }
    }

    protected void applyCSSMinMaxWidth(CssContext c) {
        if (!getStyle().isMaxWidthNone()) {
            int cssMaxWidth = getCSSMaxWidth(c);
            if (getContentWidth() > cssMaxWidth) {
                setContentWidth(cssMaxWidth);
            }
        }
        int cssMinWidth = getCSSMinWidth(c);
        if (cssMinWidth > 0 && getContentWidth() < cssMinWidth) {
            setContentWidth(cssMinWidth);
        }
    }

    private void applyCSSMinMaxHeight(CssContext c) {
        if (! getStyle().isMaxHeightNone()) {
            int cssMaxHeight = getCSSMaxHeight(c);
            if (getHeight() > cssMaxHeight) {
                setHeight(cssMaxHeight);
            }
        }
        int cssMinHeight = getCSSMinHeight(c);
        if (cssMinHeight > 0 && getHeight() < cssMinHeight) {
            setHeight(cssMinHeight);
        }
    }

    public void ensureChildren(LayoutContext c) {
        if (getChildrenContentType() == UNKNOWN) {
            BoxBuilder.createChildren(c, this);
        }
    }

    protected ContentLimitContainer buildContainerAndAnalyzePageBreaks(LayoutContext c, @Nullable ContentLimitContainer container) {
        ContentLimitContainer contentLimitContainer = new ContentLimitContainer(container, c, getAbsY());

        if (container != null) {
            container.updateTop(c, getAbsY());
            container.updateBottom(c, getAbsY() + getHeight());
        }

        for (Box b : getChildren()) {
            b.analyzePageBreaks(c, contentLimitContainer);
        }
        return contentLimitContainer;
    }

    protected void layoutChildren(LayoutContext c, int contentStart) {
        setState(State.CHILDREN_FLUX);
        ensureChildren(c);

        if (getFirstLetterStyle() != null) {
            c.getFirstLettersTracker().addStyle(getFirstLetterStyle());
        }
        if (getFirstLineStyle() != null) {
            c.getFirstLinesTracker().addStyle(getFirstLineStyle());
        }

        switch (getChildrenContentType()) {
            case INLINE -> layoutInlineChildren(c, contentStart, calcInitialBreakAtLine(c), true);
            case BLOCK -> BlockBoxing.layoutContent(c, this, contentStart);
        }

        if (getFirstLetterStyle() != null) {
            c.getFirstLettersTracker().removeLast();
        }
        if (getFirstLineStyle() != null) {
            c.getFirstLinesTracker().removeLast();
        }

        setState(State.DONE);
    }

    protected void layoutInlineChildren(
            LayoutContext c, int contentStart, int breakAtLine, boolean tryAgain) {
        InlineBoxing.layoutContent(c, this, contentStart, breakAtLine);

        if (c.isPrint() && c.isPageBreaksAllowed() && getChildCount() > 1) {
            satisfyWidowsAndOrphans(c, contentStart, tryAgain);
        }

        if (tryAgain && getStyle().isTextJustify()) {
            justifyText();
        }
    }

    private void justifyText() {
        for (Box box : getChildren()) {
            LineBox line = (LineBox) box;
            line.justify();
        }
    }

    private void satisfyWidowsAndOrphans(LayoutContext c, int contentStart, boolean tryAgain) {
        LineBox firstLineBox = (LineBox)getChild(0);
        PageBox firstPage = c.getRootLayer().getFirstPage(c, firstLineBox);

        if (firstPage == null) {
            return;
        }

        int noContentLBs = 0;
        int i = 0;
        int cCount = getChildCount();
        while (i < cCount) {
            LineBox lB = (LineBox)getChild(i);
            if (lB.getAbsY() >= firstPage.getBottom()) {
                break;
            }
            if (! lB.isContainsContent()) {
                noContentLBs++;
            }
            i++;
        }

        if (i != cCount) {
            int orphans = (int)getStyle().asFloat(CSSName.ORPHANS);
            if (i - noContentLBs < orphans) {
                setNeedPageClear(true);
            } else {
                LineBox lastLineBox = (LineBox)getChild(cCount-1);
                List<PageBox> pages = c.getRootLayer().getPages();
                PageBox lastPage = pages.get(firstPage.getPageNo()+1);
                while (lastPage.getPageNo() != pages.size() - 1 &&
                        lastPage.getBottom() < lastLineBox.getAbsY()) {
                    lastPage = pages.get(lastPage.getPageNo()+1);
                }

                noContentLBs = 0;
                i = cCount-1;
                while (i >= 0 && getChild(i).getAbsY() >= lastPage.getTop()) {
                    LineBox lB = (LineBox)getChild(i);
                    if (lB.getAbsY() < lastPage.getTop()) {
                        break;
                    }
                    if (! lB.isContainsContent()) {
                        noContentLBs++;
                    }
                    i--;
                }

                int widows = (int)getStyle().asFloat(CSSName.WIDOWS);
                if (cCount - 1 - i - noContentLBs < widows) {
                    if (cCount - 1 - widows < orphans) {
                        setNeedPageClear(true);
                    } else if (tryAgain) {
                        int breakAtLine = cCount - 1 - widows;

                        resetChildren(c);
                        removeAllChildren();

                        layoutInlineChildren(c, contentStart, breakAtLine, false);
                    }
                }
            }
        }
    }

    @CheckReturnValue
    public ContentType getChildrenContentType() {
        return _childrenContentType;
    }

    public void setChildrenContentType(ContentType contentType) {
        _childrenContentType = contentType;
    }

    public List<Styleable> getInlineContent() {
        return _inlineContent;
    }

    public final void setInlineContent(List<Styleable> inlineContent) {
        _inlineContent = inlineContent;
        nowrapSegments = null;

        for (Styleable child : inlineContent) {
            if (child instanceof Box childBox) {
                childBox.setContainingBlock(this);
            }
        }
    }

    protected boolean isSkipWhenCollapsingMargins() {
        return false;
    }

    protected boolean isMayCollapseMarginsWithChildren() {
        return !isRoot() && getStyle().isMayCollapseMarginsWithChildren();
    }

    // This will require a rethink if we ever truly layout incrementally
    // Should only ever collapse top margin and pick up collapsable
    // bottom margins by looking back up the tree.
    private void collapseMargins(LayoutContext c) {
        if (! isTopMarginCalculated() || ! isBottomMarginCalculated()) {
            recalculateMargin(c);
            RectPropertySet margin = getMargin(c);

            if (! isTopMarginCalculated() && ! isBottomMarginCalculated() && isVerticalMarginsAdjoin(c)) {
                MarginCollapseResult collapsedMargin =
                        _pendingCollapseCalculation != null ?
                                _pendingCollapseCalculation : new MarginCollapseResult();
                collapseEmptySubtreeMargins(c, collapsedMargin);
                setCollapsedBottomMargin(c, margin, collapsedMargin);
            } else {
                if (! isTopMarginCalculated()) {
                    MarginCollapseResult collapsedMargin =
                            _pendingCollapseCalculation != null ?
                                    _pendingCollapseCalculation : new MarginCollapseResult();

                    collapseTopMargin(c, true, collapsedMargin);
                    if ((int) margin.top() != collapsedMargin.getMargin()) {
                        setMarginTop(c, collapsedMargin.getMargin());
                    }
                }

                if (! isBottomMarginCalculated()) {
                    MarginCollapseResult collapsedMargin = new MarginCollapseResult();
                    collapseBottomMargin(c, true, collapsedMargin);

                    setCollapsedBottomMargin(c, margin, collapsedMargin);
                }
            }
        }
    }

    private void setCollapsedBottomMargin(LayoutContext c, RectPropertySet margin, MarginCollapseResult collapsedMargin) {
        BlockBox next = null;
        if (! isInline()) {
            next = getNextCollapsableSibling(collapsedMargin);
        }
        if (! (next == null || next instanceof AnonymousBlockBox) &&
                collapsedMargin.hasMargin()) {
            next._pendingCollapseCalculation = collapsedMargin;
            setMarginBottom(c, 0);
        } else if ((int) margin.bottom() != collapsedMargin.getMargin()) {
            setMarginBottom(c, collapsedMargin.getMargin());
        }
    }

    private BlockBox getNextCollapsableSibling(MarginCollapseResult collapsedMargin) {
        BlockBox next = (BlockBox) getNextSibling();
        while (next != null) {
            if (next instanceof AnonymousBlockBox anonymousBlockBox) {
                anonymousBlockBox.provideSiblingMarginToFloats(collapsedMargin.getMargin());
            }
            if (! next.isSkipWhenCollapsingMargins()) {
                break;
            } else {
                next = (BlockBox) next.getNextSibling();
            }
        }
        return next;
    }

    private void collapseTopMargin(
            LayoutContext c, boolean calculationRoot, MarginCollapseResult result) {
        if (! isTopMarginCalculated()) {
            if (! isSkipWhenCollapsingMargins()) {
                calcDimensions(c);
                if (c.isPrint() && getStyle().isDynamicAutoWidthApplicable()) {
                    // Force recalculation once box is positioned
                    setDimensionsCalculated(false);
                }
                RectPropertySet margin = getMargin(c);
                result.update((int) margin.top());

                if (! calculationRoot && (int) margin.top() != 0) {
                    setMarginTop(c, 0);
                }

                if (isMayCollapseMarginsWithChildren() && isNoTopPaddingOrBorder(c)) {
                    ensureChildren(c);
                    if (getChildrenContentType() == ContentType.BLOCK) {
                        for (Box box : getChildren()) {
                            BlockBox child = (BlockBox) box;
                            child.collapseTopMargin(c, false, result);

                            if (child.isSkipWhenCollapsingMargins()) {
                                continue;
                            }

                            break;
                        }
                    }
                }
            }

            setTopMarginCalculated(true);
        }
    }

    private void collapseBottomMargin(
            LayoutContext c, boolean calculationRoot, MarginCollapseResult result) {
        if (! isBottomMarginCalculated()) {
            if (! isSkipWhenCollapsingMargins()) {
                calcDimensions(c);
                if (c.isPrint() && getStyle().isDynamicAutoWidthApplicable()) {
                    // Force recalculation once box is positioned
                    setDimensionsCalculated(false);
                }
                RectPropertySet margin = getMargin(c);
                result.update((int) margin.bottom());

                if (! calculationRoot && (int) margin.bottom() != 0) {
                    setMarginBottom(c, 0);
                }

                if (isMayCollapseMarginsWithChildren() &&
                        ! getStyle().isTable() && isNoBottomPaddingOrBorder(c)) {
                    ensureChildren(c);
                    if (getChildrenContentType() == ContentType.BLOCK) {
                        for (int i = getChildCount() - 1; i >= 0; i--) {
                            BlockBox child = (BlockBox) getChild(i);

                            if (child.isSkipWhenCollapsingMargins()) {
                                continue;
                            }

                            child.collapseBottomMargin(c, false, result);

                            break;
                        }
                    }
                }
            }

            setBottomMarginCalculated(true);
        }
    }

    private boolean isNoTopPaddingOrBorder(LayoutContext c) {
        RectPropertySet padding = getPadding(c);
        BorderPropertySet border = getBorder(c);

        return (int) padding.top() == 0 && (int) border.top() == 0;
    }

    private boolean isNoBottomPaddingOrBorder(LayoutContext c) {
        RectPropertySet padding = getPadding(c);
        BorderPropertySet border = getBorder(c);

        return (int) padding.bottom() == 0 && (int) border.bottom() == 0;
    }

    private void collapseEmptySubtreeMargins(LayoutContext c, MarginCollapseResult result) {
        RectPropertySet margin = getMargin(c);
        result.update((int) margin.top());
        result.update((int) margin.bottom());

        setMarginTop(c, 0);
        setTopMarginCalculated(true);
        setMarginBottom(c, 0);
        setBottomMarginCalculated(true);

        ensureChildren(c);
        if (getChildrenContentType() == ContentType.BLOCK) {
            for (Box box : getChildren()) {
                BlockBox child = (BlockBox) box;
                child.collapseEmptySubtreeMargins(c, result);
            }
        }
    }

    private boolean isVerticalMarginsAdjoin(LayoutContext c) {
        CalculatedStyle style = getStyle();

        BorderPropertySet borderWidth = style.getBorder(c);
        RectPropertySet padding = getPadding(c);

        boolean bordersOrPadding =
                (int) borderWidth.top() != 0 || (int) borderWidth.bottom() != 0 ||
                        (int) padding.top() != 0 || (int) padding.bottom() != 0;

        if (bordersOrPadding) {
            return false;
        }

        ensureChildren(c);
        if (getChildrenContentType() == ContentType.INLINE) {
            return false;
        } else if (getChildrenContentType() == ContentType.BLOCK) {
            for (Box box : getChildren()) {
                BlockBox child = (BlockBox) box;
                if (child.isSkipWhenCollapsingMargins() || !child.isVerticalMarginsAdjoin(c)) {
                    return false;
                }
            }
        }

        return style.asFloat(CSSName.MIN_HEIGHT) == 0 &&
                (isAutoHeight() || style.asFloat(CSSName.HEIGHT) == 0);
    }

    public boolean isTopMarginCalculated() {
        return _topMarginCalculated;
    }

    public void setTopMarginCalculated(boolean topMarginCalculated) {
        _topMarginCalculated = topMarginCalculated;
    }

    public boolean isBottomMarginCalculated() {
        return _bottomMarginCalculated;
    }

    public void setBottomMarginCalculated(boolean bottomMarginCalculated) {
        _bottomMarginCalculated = bottomMarginCalculated;
    }

    protected int getCSSWidth(CssContext c) {
        return getCSSWidth(c, false);
    }

    protected int getCSSWidth(CssContext c, boolean shrinkingToFit) {
        if (! isAnonymous()) {
            if (! getStyle().isAutoWidth()) {
                if (shrinkingToFit && ! getStyle().isAbsoluteWidth()) {
                    return -1;
                } else {
                    int result = (int) getStyle().getFloatPropertyProportionalWidth(
                            CSSName.WIDTH, getContainingBlock().getContentWidth(), c);
                    return result >= 0 ? result : -1;
                }
            }
        }

        return -1;
    }

    protected int getCSSFitToWidth(CssContext c) {
        if (! isAnonymous()) {
            if (! getStyle().isIdent(CSSName.FS_FIT_IMAGES_TO_WIDTH, IdentValue.AUTO))
            {
                int result = (int) getStyle().getFloatPropertyProportionalWidth(
                        CSSName.FS_FIT_IMAGES_TO_WIDTH, getContainingBlock().getContentWidth(), c);
                return result >= 0 ? result : -1;
            }
        }

        return -1;
    }

    public int getCSSHeight(CssContext c) {
        if (! isAnonymous()) {
            if (! isAutoHeight()) {
                if (getStyle().hasAbsoluteUnit(CSSName.HEIGHT)) {
                    return (int)getStyle().getFloatPropertyProportionalHeight(CSSName.HEIGHT, 0, c);
                } else {
                    return (int)getStyle().getFloatPropertyProportionalHeight(
                            CSSName.HEIGHT,
                            ((BlockBox)getContainingBlock()).getCSSHeight(c),
                            c);
                }
            }
        }

        return -1;
    }

    public boolean isAutoHeight() {
        if (getStyle().isAutoHeight()) {
            return true;
        } else if (getStyle().hasAbsoluteUnit(CSSName.HEIGHT)) {
            return false;
        } else {
            // We have a percentage height, defer to our block parent (if applicable)
            Box cb = getContainingBlock();
            if (cb.isStyled() && cb instanceof BlockBox blockBox) {
                return blockBox.isAutoHeight();
            } else return !(cb instanceof BlockBox) || !cb.isInitialContainingBlock();
        }
    }

    private int getCSSMinWidth(CssContext c) {
        int result = getStyle().getMinWidth(c, getContainingBlockWidth());
        if (result > 0 && getStyle().isBorderBox()) {
            // min-width in border-box mode refers to the total outer width.
            // Subtract paddingBorderWidth so calcMinMaxWidth stores the correct
            // content-width floor — preventing AutoTableLayout from over-allocating
            // the column before applyCSSMinMaxWidth runs.
            RectPropertySet padding = getPadding(c);
            BorderPropertySet border = getBorder(c);
            int paddingBorderWidth = (int) padding.width() + (int) border.width();
            result = Math.max(0, result - paddingBorderWidth);
        }
        return result;
    }

    private int getCSSMaxWidth(CssContext c) {
        int result = getStyle().getMaxWidth(c, getContainingBlockWidth());
        if (getStyle().isBorderBox()) {
            // max-width in border-box mode refers to the total outer width.
            // Subtract paddingBorderWidth to convert to a content-width ceiling
            // so calcMinMaxWidth and applyCSSMinMaxWidth both operate on the
            // same axis as contentWidth.
            RectPropertySet padding = getPadding(c);
            BorderPropertySet border = getBorder(c);
            int paddingBorderWidth = (int) padding.width() + (int) border.width();
            result = Math.max(0, result - paddingBorderWidth);
        }
        return result;
    }

    private int getCSSMinHeight(CssContext c) {
        return getStyle().getMinHeight(c, getContainingBlockCSSHeight(c));
    }

    private int getCSSMaxHeight(CssContext c) {
        return getStyle().getMaxHeight(c, getContainingBlockCSSHeight(c));
    }

    // Use only when the height of the containing block is required for
    // resolving percentage values.  Does not represent the actual (resolved) height
    // of the containing block.
    private int getContainingBlockCSSHeight(CssContext c) {
        if (! getContainingBlock().isStyled() ||
                getContainingBlock().getStyle().isAutoHeight()) {
            return 0;
        } else {
            if (getContainingBlock().getStyle().hasAbsoluteUnit(CSSName.HEIGHT)) {
                return (int) getContainingBlock().getStyle().getFloatPropertyProportionalTo(
                        CSSName.HEIGHT, 0, c);
            } else {
                return 0;
            }
        }
    }

    private int calcShrinkToFitWidth(LayoutContext c) {
        calcMinMaxWidth(c);

        return Math.min(Math.max(getMinWidth(), getAvailableWidth(c)), getMaxWidth());
    }

    protected int getAvailableWidth(LayoutContext c) {
        if (! getStyle().isAbsolute()) {
            return getContainingBlockWidth();
        } else {
            int left = 0;
            int right = 0;
            if (! getStyle().isIdent(CSSName.LEFT, IdentValue.AUTO)) {
                left =
                        (int) getStyle().getFloatPropertyProportionalTo(CSSName.LEFT,
                                getContainingBlock().getContentWidth(), c);
            }

            if (! getStyle().isIdent(CSSName.RIGHT, IdentValue.AUTO)) {
                right =
                        (int) getStyle().getFloatPropertyProportionalTo(CSSName.RIGHT,
                                getContainingBlock().getContentWidth(), c);
            }

            return getContainingBlock().getPaddingWidth(c) - left - right;
        }
    }

    protected boolean isFixedWidthAdvisoryOnly() {
        return false;
    }


    private void recalculateMargin(LayoutContext c) {
        if (isTopMarginCalculated() && isBottomMarginCalculated()) {
            return;
        }

        // Check if we're a potential candidate upfront to avoid expensive
        // getStyleMargin(c, false) call
        FSDerivedValue topMargin = getStyle().valueByName(CSSName.MARGIN_TOP);
        boolean resetTop = topMargin instanceof LengthValue && ! topMargin.hasAbsoluteUnit();

        FSDerivedValue bottomMargin = getStyle().valueByName(CSSName.MARGIN_BOTTOM);
        boolean resetBottom = bottomMargin instanceof LengthValue && ! bottomMargin.hasAbsoluteUnit();

        if (! resetTop && ! resetBottom) {
            return;
        }

        RectPropertySet styleMargin = getStyleMarginNoCache(c);
        RectPropertySet workingMargin = getMargin(c);

        // A shrink-to-fit calculation may have set incorrect values for
        // percentage margins (as the containing block width
        // hasn't been calculated yet).  Reset top and bottom margins
        // in this case.
        if (! isTopMarginCalculated() &&
                styleMargin.top() != workingMargin.top()) {
            setMarginTop(c, (int) styleMargin.top());
        }

        if (! isBottomMarginCalculated() &&
                styleMargin.bottom() != workingMargin.bottom()) {
            setMarginBottom(c, (int) styleMargin.bottom());
        }
    }

    public void calcMinMaxWidth(LayoutContext c) {
        if (! isMinMaxCalculated()) {
            RectPropertySet margin = getMargin(c);
            BorderPropertySet border = getBorder(c);
            RectPropertySet padding = getPadding(c);

            int width = getCSSWidth(c, true);

            if (width == -1) {
                if (isReplaced()) {
                    width = getReplacedElement().getIntrinsicWidth();
                } else {
                    int height = getCSSHeight(c);
                    ReplacedElement re = c.getReplacedElementFactory().createReplacedElement(
                            c, this, c.getUac(), width, height);
                    if (re != null) {
                        re = fitReplacedElement(c, re);
                        setReplacedElement(re);
                        width = getReplacedElement().getIntrinsicWidth();
                    }
                }
            }

            if (isReplaced() || width != -1 && ! isFixedWidthAdvisoryOnly()) {
                _minWidth = _maxWidth =
                        (int) margin.left() + (int) border.left() + (int) padding.left() +
                                width +
                                (int) margin.right() + (int) border.right() + (int) padding.right();
            } else {
                int cw = -1;
                if (width != -1) {
                    // Set a provisional content width on table cells so
                    // percentage values resolve correctly (but save and reset
                    // the existing value)
                    cw = getContentWidth();
                    setContentWidth(width);
                }

                _minWidth = _maxWidth =
                        (int) margin.left() + (int) border.left() + (int) padding.left() +
                                (int) margin.right() + (int) border.right() + (int) padding.right();

                int minimumMaxWidth = _maxWidth;
                if (width != -1) {
                    minimumMaxWidth += width;
                }

                ensureChildren(c);

                switch (getChildrenContentType()) {
                    case BLOCK -> calcMinMaxWidthBlockChildren(c);
                    case INLINE -> calcMinMaxWidthInlineChildren(c);
                }

                if (minimumMaxWidth > _maxWidth) {
                    _maxWidth = minimumMaxWidth;
                }

                if (cw != -1) {
                    setContentWidth(cw);
                }
            }

            if (! isReplaced()) {
                calcMinMaxCSSMinMaxWidth(c, margin, border, padding);
            }

            setMinMaxCalculated(true);
        }
    }

    private ReplacedElement fitReplacedElement(LayoutContext c,
            ReplacedElement re)
    {
        int maxImageWidth = getCSSFitToWidth(c);
        if (maxImageWidth > -1 && re.getIntrinsicWidth() > maxImageWidth)
        {
            double oldWidth = re.getIntrinsicWidth();
            double scale = maxImageWidth /oldWidth;
            int height = (int)Math.rint(scale * re.getIntrinsicHeight());
            if (height == 0 && maxImageWidth > 0 && re.getIntrinsicHeight() > 0) {
                height = 1; // a very thin image should not disappear
            }
            re = c.getReplacedElementFactory().createReplacedElement(
                    c, this, c.getUac(), maxImageWidth, height);
        }
        return re;
    }

    private void calcMinMaxCSSMinMaxWidth(
            LayoutContext c, RectPropertySet margin, BorderPropertySet border,
            RectPropertySet padding) {
        int cssMinWidth = getCSSMinWidth(c);
        if (cssMinWidth > 0) {
            cssMinWidth +=
                    (int) margin.left() + (int) border.left() + (int) padding.left() +
                            (int) margin.right() + (int) border.right() + (int) padding.right();
            if (_minWidth < cssMinWidth) {
                _minWidth = cssMinWidth;
            }
        }
        if (! getStyle().isMaxWidthNone()) {
            int cssMaxWidth = getCSSMaxWidth(c);
            cssMaxWidth +=
                    (int) margin.left() + (int) border.left() + (int) padding.left() +
                            (int) margin.right() + (int) border.right() + (int) padding.right();
            if (_maxWidth > cssMaxWidth) {
                _maxWidth = Math.max(cssMaxWidth, _minWidth);
            }
        }
    }

    private void calcMinMaxWidthBlockChildren(LayoutContext c) {
        int childMinWidth = 0;
        int childMaxWidth = 0;

        for (Box box : getChildren()) {
            BlockBox child = (BlockBox) box;
            child.calcMinMaxWidth(c);
            if (child.getMinWidth() > childMinWidth) {
                childMinWidth = child.getMinWidth();
            }
            if (child.getMaxWidth() > childMaxWidth) {
                childMaxWidth = child.getMaxWidth();
            }
        }

        _minWidth += childMinWidth;
        _maxWidth += childMaxWidth;
    }

    private void calcMinMaxWidthInlineChildren(LayoutContext c) {
        int textIndent = (int) getStyle().getFloatPropertyProportionalWidth(
                CSSName.TEXT_INDENT, getContentWidth(), c);

        if (getStyle().isListItem() && getStyle().isListMarkerInside()) {
            MarkerData markerData = initMarkerData(c);
            textIndent += markerData.getLayoutWidth();
        }

        int childMinWidth = 0;
        int childMaxWidth = 0;
        int lineWidth = 0;

        InlineBox trimmableIB = null;
        nowrapSegments = null;
        NowrapRun run = new NowrapRun();
        boolean trimmedLeadingSpace = false;

        // The inline box whose last word the next text may continue, and the width of the word so far (#752)
        InlineBox openWordEnd = null;
        int openWordWidth = 0;
        // The margin, border and padding of the elements starting before the next text, which go with its first word
        int pendingStartWidth = 0;

        for (int index = 0; index < _inlineContent.size(); index++) {
            Styleable child = _inlineContent.get(index);
            if (child.getStyle().isAbsolute() || child.getStyle().isFixed() || child.getStyle().isRunning()) {
                continue;
            }

            boolean atomic = child.getStyle().isInlineBlock() || child.getStyle().isInlineTable();
            CalculatedStyle surrounding = atomic ? child.getStyle().getParent() : child.getStyle();
            boolean nowrap = surrounding != null && surrounding.getWhitespace() == IdentValue.NOWRAP;
            if (!nowrap && atomic && !child.getStyle().isFloated()) {
                run.finish();
            }

            if (child.getStyle().isFloated() || atomic) {
                if (child.getStyle().isFloated() && child.getStyle().isCleared()) {
                    if (trimmableIB != null) {
                        lineWidth -= trimmableIB.getTrailingSpaceWidth(c);
                    }
                    if (lineWidth > childMaxWidth) {
                        childMaxWidth = lineWidth;
                    }
                    lineWidth = 0;
                }
                trimmableIB = null;
                if (!child.getStyle().isFloated()) {
                    if (nowrap) {
                        run.openingEdges += pendingStartWidth;
                    }
                    openWordEnd = null;
                    pendingStartWidth = 0;
                }
                BlockBox block = (BlockBox) child;
                block.calcMinMaxWidth(c);
                lineWidth += block.getMaxWidth();
                if (nowrap && !child.getStyle().isFloated()) {
                    run.add(c, index, block, block.getMinWidth());
                    childMaxWidth = Math.max(childMaxWidth, block.getMinWidth());
                }
                // A negative margin elsewhere in the run can make it narrower than this box.
                childMinWidth = Math.max(childMinWidth, block.getMinWidth());
            } else { /* child.getStyle().isInline() */
                InlineBox iB = (InlineBox) child;
                IdentValue whitespace = iB.getStyle().getWhitespace();
                iB.calcMinMaxWidth(c, getContentWidth(), lineWidth == 0);

                if (whitespace != IdentValue.NOWRAP) {
                    run.finishBefore(c, index, iB);
                }
                if (whitespace == IdentValue.NOWRAP) {
                    // A change of white-space can split a run, so keep each box's own minimum too.
                    childMinWidth = Math.max(childMinWidth, iB.getMinWidth());
                    run.openingEdges += pendingStartWidth;
                    if (openWordEnd != null && !iB.getText().isEmpty() &&
                            !InlineBoxing.canBreakBetweenNowrap(c, openWordEnd, iB)) {
                        run.laidOutPrefix += openWordWidth;
                    }
                    int width = iB.nowrapWidth(c, getContentWidth());
                    if (iB.getText().isEmpty()) {
                        run.addEdge(iB, width);
                    } else {
                        run.add(c, index, iB, width);
                        trimmableIB = iB;
                        trimmedLeadingSpace = lineWidth == 0;
                    }
                    lineWidth += textIndent + iB.getMaxWidth();
                    if (!iB.getText().isEmpty()) {
                        openWordEnd = null;
                    }
                    pendingStartWidth = 0;
                } else if (whitespace == IdentValue.PRE) {
                    if (trimmableIB != null) {
                        lineWidth -= trimmableIB.getTrailingSpaceWidth(c);
                    }
                    trimmableIB = null;
                    if (lineWidth > childMaxWidth) {
                        childMaxWidth = lineWidth;
                    }
                    lineWidth = textIndent + iB.getFirstLineWidth();
                    if (lineWidth > childMinWidth) {
                        childMinWidth = lineWidth;
                    }
                    lineWidth = iB.getMaxWidth();
                    if (lineWidth > childMinWidth) {
                        childMinWidth = lineWidth;
                    }
                    if (childMinWidth > childMaxWidth) {
                        childMaxWidth = childMinWidth;
                    }
                    lineWidth = 0;
                    openWordEnd = null;
                    pendingStartWidth = 0;
                } else if (whitespace == IdentValue.PRE_WRAP || whitespace == IdentValue.PRE_LINE) {
                    lineWidth += textIndent + iB.getFirstLineWidth();
                    if (trimmableIB != null) {
                        lineWidth -= trimmableIB.getTrailingSpaceWidth(c);
                    }
                    if (lineWidth > childMaxWidth) {
                        childMaxWidth = lineWidth;
                    }

                    if (iB.getMaxWidth() > childMaxWidth) {
                        childMaxWidth = iB.getMaxWidth();
                    }
                    if (iB.getMinWidth() > childMinWidth) {
                        childMinWidth = iB.getMinWidth();
                    }
                    if (whitespace == IdentValue.PRE_LINE) {
                        trimmableIB = iB;
                    } else {
                        trimmableIB = null;
                    }
                    lineWidth = 0;
                    openWordEnd = null;
                    pendingStartWidth = 0;
                } else /* if (whitespace == IdentValue.NORMAL) */ {
                    lineWidth += textIndent + iB.getMaxWidth();
                    if (iB.getMinWidth() > childMinWidth) {
                        childMinWidth = textIndent + iB.getMinWidth();
                    }
                    trimmableIB = iB;

                    if (iB.getStyle().getWordWrap() == IdentValue.BREAK_WORD) {
                        openWordEnd = null;
                    pendingStartWidth = 0;
                    } else if (!iB.hasWords()) {
                        // An element starts or ends here without text: the margin, border and padding where it ends go
                        // with the word before, and those where it starts (or of an empty element) with the word after
                        if (iB.isStartsHere() || openWordEnd == null || pendingStartWidth > 0) {
                            pendingStartWidth += iB.getMaxWidth();
                        } else {
                            openWordWidth += iB.getMaxWidth();
                            if (openWordWidth > childMinWidth) {
                                childMinWidth = openWordWidth;
                            }
                        }
                    } else {
                        int firstWordWidth = pendingStartWidth + iB.firstWordWidth();
                        if (openWordEnd != null && continuesWord(c, openWordEnd, iB)) {
                            firstWordWidth += openWordWidth;
                        } else if (!iB.breaksInside()) {
                            firstWordWidth += textIndent;
                        }
                        if (firstWordWidth > childMinWidth) {
                            childMinWidth = firstWordWidth;
                        }
                        openWordWidth = iB.breaksInside() ? iB.lastWordWidth() : firstWordWidth;
                        openWordEnd = iB;
                        pendingStartWidth = 0;
                    }
                }

                if (textIndent > 0) {
                    textIndent = 0;
                }
            }
        }

        if (trimmableIB != null) {
            boolean nowrap = trimmableIB.getStyle().getWhitespace() == IdentValue.NOWRAP;
            int trailingSpace = nowrap ?
                    trimmableIB.nowrapTrailingSpaceWidth(c, trimmedLeadingSpace) : trimmableIB.getTrailingSpaceWidth(c);
            lineWidth -= trailingSpace;
            if (nowrap) {
                run.width -= trailingSpace;
                run.preferred -= trailingSpace;
            }
        }
        run.finish();
        childMinWidth = Math.max(childMinWidth, run.minimum);
        childMaxWidth = Math.max(childMaxWidth, Math.max(run.minimum, run.maximum));
        if (lineWidth > childMaxWidth) {
            childMaxWidth = lineWidth;
        }
        // No word follows the elements starting after the last word
        if (openWordEnd != null && openWordWidth + pendingStartWidth > childMinWidth) {
            childMinWidth = openWordWidth + pendingStartWidth;
        }

        _minWidth += childMinWidth;
        _maxWidth += childMaxWidth;
    }

    /** Measure each unbreakable run once, using the same boundaries as line layout (#795). */
    private final class NowrapRun {
        private @Nullable Styleable previous;
        private int width;
        // Text before this segment can continue its first word, but has already used space on the line.
        private int laidOutPrefix;
        private int openingEdges;
        private @Nullable InlineBoundaryBreaks boundaries;
        private int last;
        private int start;
        private boolean hasAtom;
        private int minimum;
        private int preferred;
        private int maximum;

        void addEdge(InlineBox box, int edgeWidth) {
            // Closing edges stay with the preceding content. Opening edges follow the next box across a break.
            preferred += edgeWidth;
            if (!box.isEndsHere()) {
                openingEdges += edgeWidth;
            } else {
                width += edgeWidth;
            }
        }

        void add(LayoutContext c, int index, Styleable box, int boxWidth) {
            if (previous != null && InlineBoxing.canBreakBetweenNowrap(c, previous, box)) {
                recordWidth();
            }
            if (previous == null) {
                start = index;
            }
            hasAtom |= box instanceof BlockBox;
            preferred += boxWidth;
            width += openingEdges + boxWidth;
            openingEdges = 0;
            previous = box;
            last = index;
        }

        void finishBefore(LayoutContext c, int index, InlineBox next) {
            // A normal suffix can continue the last word through several inline boxes.
            // The edges before index already belong to the measured segment.
            if (previous != null && next.getStyle().getWhitespace() == IdentValue.NORMAL) {
                if (boundaries == null) {
                    boundaries = new InlineBoundaryBreaks(c, _inlineContent, getContentWidth());
                }
                width += boundaries.continuationWidth(last, index);
            }
            finish();
        }

        void finish() {
            maximum = Math.max(maximum, preferred);
            preferred = 0;
            width += openingEdges;
            openingEdges = 0;
            recordWidth();
        }

        private void recordWidth() {
            if (hasAtom) {
                if (nowrapSegments == null) {
                    nowrapSegments = new int[_inlineContent.size()];
                }
                nowrapSegments[start] = width;
                hasAtom = false;
            }
            previous = null;
            minimum = Math.max(minimum, laidOutPrefix + width);
            laidOutPrefix = 0;
            width = 0;
        }
    }

    /**
     * Whether the text of {@code next} continues the last word of {@code previous}, that is, whether the line may not
     * break between them. The boundary of an inline box is ignored in finding where a line may break
     * (<a href="https://www.w3.org/TR/css-text-3/#text-encoding">CSS Text 3, § 1.5</a>): {@code aaa<span>bbb</span>} is
     * the one word {@code aaabbb}, and so is {@code aaa&#160;<span>bbb</span>}, as a no-break space does not let the line
     * break after it (#752).
     */
    private static boolean continuesWord(LayoutContext c, InlineBox previous, InlineBox next) {
        String text = previous.lastWord() + next.firstWord();
        int boundary = previous.lastWord().length();
        BreakPointsProvider breakPoints = Breaker.getBreakPointsProvider(text, c, next.getElement(), next.getStyle());
        for (BreakPoint bp = breakPoints.next(); bp.position() != BreakIterator.DONE; bp = breakPoints.next()) {
            if (bp.position() >= boundary) {
                return bp.position() != boundary;
            }
        }
        return true;
    }

    public int getMaxWidth() {
        return _maxWidth;
    }

    protected void setMaxWidth(int maxWidth) {
        _maxWidth = maxWidth;
    }

    /** Width to reserve at the start of an unbreakable segment containing an inline block or table. */
    public int getNowrapSegmentWidth(int index) {
        return nowrapSegments == null ? 0 : nowrapSegments[index];
    }

    public int getMinWidth() {
        return _minWidth;
    }

    protected void setMinWidth(int minWidth) {
        _minWidth = minWidth;
    }

    public void styleText(LayoutContext c) {
        styleText(c, getStyle());
    }

    // FIXME Should be expanded into generic restyle facility
    public void styleText(LayoutContext c, CalculatedStyle style) {
        if (getChildrenContentType() == ContentType.INLINE) {
            Deque<CalculatedStyle> styles = new LinkedList<>();
            styles.add(style);
            for (Styleable child : _inlineContent) {
                if (child instanceof InlineBox iB) {

                    if (iB.isStartsHere()) {
                        CascadedStyle cs;
                        if (iB.getElement() != null) {
                            if (iB.getPseudoElementOrClass() == null) {
                                cs = c.getCss().getCascadedStyle(iB.getElement(), false);
                            } else {
                                cs = c.getCss().getPseudoElementStyle(
                                        iB.getElement(), iB.getPseudoElementOrClass());
                            }
                            styles.add(styles.getLast().deriveStyle(cs));
                        } else {
                            styles.add(style.createAnonymousStyle(IdentValue.INLINE));
                        }
                    }

                    iB.setStyle(styles.getLast());
                    iB.applyTextTransform();

                    if (iB.isEndsHere()) {
                        styles.removeLast();
                    }
                }
            }
        }
    }

    @Override
    protected void calcChildPaintingInfo(
            final CssContext c, final PaintingInfo result, final boolean useCache) {
        if (getPersistentBFC() != null) {
            getPersistentBFC().getFloatManager().performFloatOperation(
                    floater -> {
                        PaintingInfo info = floater.calcPaintingInfo(c, useCache);
                        moveIfGreater(
                                result.getOuterMarginCorner(),
                                info.getOuterMarginCorner());
                    });
        }
        super.calcChildPaintingInfo(c, result, useCache);
    }

    @Nullable
    public CascadedStyle getFirstLetterStyle() {
        return _firstLetterStyle;
    }

    public void setFirstLetterStyle(CascadedStyle firstLetterStyle) {
        _firstLetterStyle = firstLetterStyle;
    }

    @Nullable
    public CascadedStyle getFirstLineStyle() {
        return _firstLineStyle;
    }

    public void setFirstLineStyle(CascadedStyle firstLineStyle) {
        _firstLineStyle = firstLineStyle;
    }

    protected boolean isMinMaxCalculated() {
        return _minMaxCalculated;
    }

    protected void setMinMaxCalculated(boolean minMaxCalculated) {
        _minMaxCalculated = minMaxCalculated;
    }

    protected void setDimensionsCalculated(boolean dimensionsCalculated) {
        _dimensionsCalculated = dimensionsCalculated;
    }

    private boolean isDimensionsCalculated() {
        return _dimensionsCalculated;
    }

    protected void setNeedShrinkToFitCalculation(boolean needShrinkToFitCalculation) {
        _needShrinkToFitCalculation = needShrinkToFitCalculation;
    }

    private boolean isNeedShrinkToFitCalculation() {
        return _needShrinkToFitCalculation;
    }

    public void initStaticPos(LayoutContext c, BlockBox parent, int childOffset) {
        setX(0);
        setY(childOffset);
    }

    public int calcBaseline(LayoutContext c) {
        for (int i = 0; i < getChildCount(); i++) {
            Box b = getChild(i);
            if (b instanceof LineBox lineBox) {
                return b.getAbsY() + lineBox.getBaseline();
            } else {
                if (b instanceof TableRowBox tableRow) {
                    return b.getAbsY() + tableRow.getBaseline();
                } else {
                    int result = ((BlockBox) b).calcBaseline(c);
                    if (result != NO_BASELINE) {
                        return result;
                    }
                }
            }
        }

        return NO_BASELINE;
    }

    protected int calcInitialBreakAtLine(LayoutContext c) {
        BreakAtLineContext bContext = c.getBreakAtLineContext();
        if (bContext != null && bContext.getBlock() == this) {
            return bContext.getLine();
        }
        return 0;
    }

    public boolean isCurrentBreakAtLineContext(LayoutContext c) {
        BreakAtLineContext bContext = c.getBreakAtLineContext();
        return bContext != null && bContext.getBlock() == this;
    }

    @Nullable
    public BreakAtLineContext calcBreakAtLineContext(LayoutContext c) {
        if (! c.isPrint() || ! getStyle().isKeepWithInline()) {
            return null;
        }

        LineBox breakLine = findLastNthLineBox((int)getStyle().asFloat(CSSName.WIDOWS));
        if (breakLine != null) {
            PageBox linePage = c.getRootLayer().getLastPage(c, breakLine);
            PageBox ourPage = c.getRootLayer().getLastPage(c, this);
            if (linePage != null && ourPage != null && linePage.getPageNo() + 1 == ourPage.getPageNo()) {
                BlockBox breakBox = (BlockBox)breakLine.getParent();
                return new BreakAtLineContext(breakBox, breakBox.findOffset(breakLine));
            }
        }

        return null;
    }

    public int calcInlineBaseline(CssContext c) {
        if (isReplaced() && getReplacedElement().hasBaseline()) {
            Rectangle bounds = getContentAreaEdge(getAbsX(), getAbsY(), c);
            return bounds.y + getReplacedElement().getBaseline() - getAbsY();
        } else {
            LineBox lastLine = findLastLineBox();
            if (lastLine == null) {
                return getHeight();
            } else {
                return lastLine.getAbsY() + lastLine.getBaseline() - getAbsY();
            }
        }
    }

    public int findOffset(Box box) {
        int count = getChildCount();
        for (int i = 0; i < count; i++) {
            if (getChild(i) == box) {
                return i;
            }
        }
        return -1;
    }

    @Nullable
    public LineBox findLastNthLineBox(int count) {
        LastLineBoxContext context = new LastLineBoxContext(count);
        findLastLineBox(context);
        return context.line;
    }

    private static final class LastLineBoxContext {
        private int current;
        @Nullable
        private LineBox line;

        private LastLineBoxContext(int i) {
            current = i;
        }
    }

    private void findLastLineBox(LastLineBoxContext context) {
        ContentType type = getChildrenContentType();
        int count = getChildCount();
        if (count > 0) {
            if (type == ContentType.INLINE) {
                for (int i = count - 1; i >= 0; i--) {
                    LineBox child = (LineBox) getChild(i);
                    if (child.getHeight() > 0) {
                        context.line = child;
                        if (--context.current == 0) {
                            return;
                        }
                    }
                }
            } else if (type == ContentType.BLOCK) {
                for (int i = count - 1; i >= 0; i--) {
                    ((BlockBox) getChild(i)).findLastLineBox(context);
                    if (context.current == 0) {
                        break;
                    }
                }
            }
        }
    }

    @Nullable
    private LineBox findLastLineBox() {
        ContentType type = getChildrenContentType();
        int count = getChildCount();
        if (count > 0) {
            if (type == ContentType.INLINE) {
                for (int i = count - 1; i >= 0; i--) {
                    LineBox result = (LineBox) getChild(i);
                    if (result.getHeight() > 0) {
                        return result;
                    }
                }
            } else if (type == ContentType.BLOCK) {
                for (int i = count - 1; i >= 0; i--) {
                    LineBox result = ((BlockBox) getChild(i)).findLastLineBox();
                    if (result != null) {
                        return result;
                    }
                }
            }
        }

        return null;
    }

    @Nullable
    private LineBox findFirstLineBox() {
        ContentType type = getChildrenContentType();
        int count = getChildCount();
        if (count > 0) {
            if (type == ContentType.INLINE) {
                for (int i = 0; i < count; i++) {
                    LineBox result = (LineBox) getChild(i);
                    if (result.getHeight() > 0) {
                        return result;
                    }
                }
            } else if (type == ContentType.BLOCK) {
                for (int i = 0; i < count; i++) {
                    LineBox result = ((BlockBox) getChild(i)).findFirstLineBox();
                    if (result != null) {
                        return result;
                    }
                }
            }
        }

        return null;
    }

    public boolean isNeedsKeepWithInline(LayoutContext c) {
        if (c.isPrint() && getStyle().isKeepWithInline()) {
            LineBox line = findFirstLineBox();
            if (line != null) {
                PageBox linePage = c.getRootLayer().getFirstPage(c, line);
                PageBox ourPage = c.getRootLayer().getFirstPage(c, this);
                return linePage != null && ourPage != null && linePage.getPageNo() == ourPage.getPageNo()+1;
            }
        }

        return false;
    }

    public boolean isFloated() {
        return _floatedBoxData != null;
    }

    @Nullable
    public FloatedBoxData getFloatedBoxData() {
        return _floatedBoxData;
    }

    public void setFloatedBoxData(@Nullable FloatedBoxData floatedBoxData) {
        _floatedBoxData = floatedBoxData;
    }

    public int getChildrenHeight() {
        return _childrenHeight;
    }

    protected void setChildrenHeight(int childrenHeight) {
        _childrenHeight = childrenHeight;
    }

    public boolean isFromCaptionedTable() {
        return _fromCaptionedTable;
    }

    public void setFromCaptionedTable(boolean fromTable) {
        _fromCaptionedTable = fromTable;
    }

    @Override
    protected boolean isInlineBlock() {
        return isInline();
    }

    public boolean isInMainFlow() {
        Box flowRoot = this;
        while (flowRoot.getParent() != null) {
            flowRoot = flowRoot.getParent();
        }

        return flowRoot.isRoot();
    }

    public boolean isContainsInlineContent(LayoutContext c) {
        ensureChildren(c);
        return switch (getChildrenContentType()) {
            case INLINE -> true;
            case EMPTY -> false;
            case BLOCK -> {
                for (Box value : getChildren()) {
                    BlockBox box = (BlockBox) value;
                    if (box.isContainsInlineContent(c)) {
                        yield true;
                    }
                }
                yield false;
            }
            case UNKNOWN -> throw new RuntimeException("internal error: no children");
        };

    }

    public boolean checkPageContext(LayoutContext c) {
        if (! getStyle().isIdent(CSSName.PAGE, IdentValue.AUTO)) {
            String pageName = getStyle().getStringProperty(CSSName.PAGE);
            if ( !pageName.equals(c.getPageName()) && isInDocumentFlow() &&
                    isContainsInlineContent(c)) {
                c.setPendingPageName(pageName);
                return true;
            }
        } else if (c.getPageName() != null && isInDocumentFlow()) {
            c.setPendingPageName(null);
            return true;
        }

        return false;
    }

    public boolean isNeedsClipOnPaint(RenderingContext c) {
        return ! isReplaced() &&
            getStyle().isIdent(CSSName.OVERFLOW, IdentValue.HIDDEN) &&
            getStyle().isOverflowApplies();
    }


    protected void propagateExtraSpace(
            LayoutContext c,
            ContentLimitContainer parentContainer, ContentLimitContainer currentContainer,
            int extraTop, int extraBottom) {
        int start = currentContainer.getInitialPageNo();
        int end = currentContainer.getLastPageNo();
        int current = start;

        while (current <= end) {
            ContentLimit contentLimit =
                currentContainer.getContentLimit(current);

            if (current != start) {
                int top = contentLimit.getTop();
                if (top != ContentLimit.UNDEFINED) {
                    parentContainer.updateTop(c, top - extraTop);
                }
            }

            if (current != end) {
                int bottom = contentLimit.getBottom();
                if (bottom != ContentLimit.UNDEFINED) {
                    parentContainer.updateBottom(c, bottom + extraBottom);
                }
            }

            current++;
        }
    }

    private static class MarginCollapseResult {
        private int maxPositive;
        private int maxNegative;

        public void update(int value) {
            if (value < 0 && value < maxNegative) {
                maxNegative = value;
            }

            if (value > 0 && value > maxPositive) {
                maxPositive = value;
            }
        }

        public int getMargin() {
            return maxPositive + maxNegative;
        }

        public boolean hasMargin() {
            return maxPositive != 0 || maxNegative != 0;
        }
    }
}
