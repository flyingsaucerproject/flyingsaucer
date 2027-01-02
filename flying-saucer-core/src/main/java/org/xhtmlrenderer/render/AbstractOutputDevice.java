/*
 * {{{ header & license
 * Copyright (c) 2006 Wisconsin Court System
 *
 * This program is free software; you can redistribute it and/or
 * modify it under the terms of the GNU Lesser General Public License
 * as published by the Free Software Foundation; either version 2.1
 * of the License, or (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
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
import org.w3c.dom.css.CSSPrimitiveValue;
import org.xhtmlrenderer.css.constants.CSSName;
import org.xhtmlrenderer.css.constants.IdentValue;
import org.xhtmlrenderer.css.parser.FSColor;
import org.xhtmlrenderer.css.parser.FSRGBColor;
import org.xhtmlrenderer.css.parser.PropertyValue;
import org.xhtmlrenderer.css.style.BackgroundLayer;
import org.xhtmlrenderer.css.style.BackgroundSize;
import org.xhtmlrenderer.css.style.CalculatedStyle;
import org.xhtmlrenderer.css.style.CssContext;
import org.xhtmlrenderer.css.style.derived.BorderPropertySet;
import org.xhtmlrenderer.css.style.derived.FSLinearGradient;
import org.xhtmlrenderer.css.style.derived.LengthValue;
import org.xhtmlrenderer.css.value.FontSpecification;
import org.xhtmlrenderer.extend.FSImage;
import org.xhtmlrenderer.extend.OutputDevice;
import org.xhtmlrenderer.layout.TextUtil;
import org.xhtmlrenderer.util.Configuration;
import org.xhtmlrenderer.util.Uu;

import java.awt.*;
import java.awt.geom.Area;
import java.util.List;

import static org.xhtmlrenderer.css.constants.IdentValue.NORMAL;

/**
 * An abstract implementation of an {@link OutputDevice}.  It provides complete
 * implementations for many {@code OutputDevice} methods.
 */
public abstract class AbstractOutputDevice<T extends FSImage, FontType extends FSFont> implements OutputDevice<T, FontType> {

    @Nullable
    private FontSpecification _fontSpec;

    protected abstract void drawLine(int x1, int y1, int x2, int y2);

    @Override
    public void drawText(RenderingContext c, InlineText inlineText) {
        InlineLayoutBox iB = inlineText.getParent();
        String text = inlineText.getSubstring();

        if (text != null && !text.isEmpty()) {
            setColor(iB.textColor(c));
            setFont((FontType) iB.getStyle().getFSFont(c));
            setFontSpecification(iB.getStyle().getFontSpecification());
            JustificationInfo info = justificationInfo(c, inlineText);
            if (info != null) {
                c.getTextRenderer().drawString(
                        c.getOutputDevice(),
                        text,
                        iB.getAbsX() + inlineText.getX(), iB.getAbsY() + iB.getBaseline(),
                        info);
            } else {
                c.getTextRenderer().drawString(
                        c.getOutputDevice(),
                        text,
                        iB.getAbsX() + inlineText.getX(), iB.getAbsY() + iB.getBaseline());
            }
        }

        if (c.debugDrawFontMetrics()) {
            drawFontMetrics(c, inlineText);
        }
    }

    /**
     * The per-character adjustments to draw {@code inlineText} with: the line's
     * justification (if any) plus the style's {@code letter-spacing} (if any),
     * or {@code null} when neither applies.
     */
    @Nullable
    @CheckReturnValue
    protected JustificationInfo justificationInfo(RenderingContext c, InlineText inlineText) {
        InlineLayoutBox iB = inlineText.getParent();
        JustificationInfo info = iB.getStyle().isTextJustify() ?
                iB.getLineBox().getJustificationInfo() :
                null;

        float letterSpacing = iB.getStyle().letterSpacing(c);
        if (letterSpacing == 0.0f) {
            return info;
        }
        return info == null ?
                new JustificationInfo(letterSpacing, letterSpacing) :
                new JustificationInfo(info.nonSpaceAdjust() + letterSpacing, info.spaceAdjust() + letterSpacing);
    }

    private void drawFontMetrics(RenderingContext c, InlineText inlineText) {
        InlineLayoutBox iB = inlineText.getParent();
        String text = inlineText.getSubstring();

        setColor(new FSRGBColor(0xFF, 0x33, 0xFF));

        FSFontMetrics fm = iB.getStyle().getFSFontMetrics(null);
        int width = TextUtil.textWidth(c, iB.getStyle(), iB.getStyle().getFSFont(c), text);
        int x = iB.getAbsX() + inlineText.getX();
        int y = iB.getAbsY() + iB.getBaseline();

        drawLine(x, y, x + width, y);

        y += (int) Math.ceil(fm.getDescent());
        drawLine(x, y, x + width, y);

        y -= (int) Math.ceil(fm.getDescent());
        y -= (int) Math.ceil(fm.getAscent());
        drawLine(x, y, x + width, y);
    }

    @Override
    public void drawTextDecoration(
            RenderingContext c, InlineLayoutBox iB, TextDecoration decoration) {
        setColor(iB.getStyle().getColor());

        // the content area already includes the justification the box's own content received
        Rectangle edge = iB.getContentAreaEdge(iB.getAbsX(), iB.getAbsY(), c);

        fillRect(edge.x, iB.getAbsY() + decoration.getOffset(),
                    edge.width, decoration.getThickness());
    }

    @Override
    public void drawTextDecoration(RenderingContext c, LineBox lineBox) {
        setColor(lineBox.getStyle().getColor());
        Box parent = lineBox.getParent();
        List<TextDecoration> decorations = lineBox.getTextDecorations();
        for (TextDecoration textDecoration : decorations) {
            if (parent.getStyle().isIdent(
                    CSSName.FS_TEXT_DECORATION_EXTENT, IdentValue.BLOCK)) {
                fillRect(
                        lineBox.getAbsX(),
                        lineBox.getAbsY() + textDecoration.getOffset(),
                        parent.getAbsX() + parent.getTx() + parent.getContentWidth() - lineBox.getAbsX(),
                        textDecoration.getThickness());
            } else {
                // a justified line spans its block's content box, not its layout width
                int width = lineBox.getJustificationInfo() != null ?
                        lineBox.getJustifiedContentWidth() : lineBox.getContentWidth();
                fillRect(
                        lineBox.getAbsX(), lineBox.getAbsY() + textDecoration.getOffset(),
                        width,
                        textDecoration.getThickness());
            }
        }
    }

    @Override
    public void drawDebugOutline(RenderingContext c, Box box, FSColor color) {
        setColor(color);
        Rectangle rect = box.getMarginEdge(box.getAbsX(), box.getAbsY(), c, 0, 0);
        rect.height -= 1;
        rect.width -= 1;
        drawRect(rect.x, rect.y, rect.width, rect.height);
    }

    @Override
    public void paintCollapsedBorder(
            RenderingContext c, BorderPropertySet border, Rectangle bounds, int side) {
        BorderPainter.paint(bounds, side, border, c, 0);
    }

    @Override
    public void paintBorder(RenderingContext c, Box box) {
        if (! box.getStyle().isVisible()) {
            return;
        }

        Rectangle borderBounds = box.getPaintingBorderEdge(c);

        BorderPainter.paint(borderBounds, box.getBorderSides(), box.getBorder(c), c, 0);
    }

    @Override
    public void paintBorder(RenderingContext c, CalculatedStyle style, Rectangle edge, int sides) {
        BorderPainter.paint(edge, sides, style.getBorder(c), c, 0);
    }

    @Nullable
    private T getBackgroundImage(RenderingContext c, BackgroundLayer layer) {
        try {
            return (T) c.getUac().getImageResource(layer.image().asString()).getImage();
        } catch (Exception ex) {
            Uu.p(ex);
            return null;
        }
    }

    @Override
    public void paintBackground(
            RenderingContext c, CalculatedStyle style,
            Rectangle bounds, Rectangle bgImageContainer, BorderPropertySet border) {
        paintBackground0(c, style, bounds, bgImageContainer, border);
    }

    @Override
    public void paintBackground(RenderingContext c, Box box) {
        if (! box.getStyle().isVisible()) {
            return;
        }

        Rectangle backgroundBounds = box.getPaintingBorderEdge(c);
        BorderPropertySet border = box.getStyle().getBorder(c);
        paintBackground0(c, box.getStyle(), backgroundBounds, backgroundBounds, border);
    }

    private void paintBackground0(
            RenderingContext c, CalculatedStyle style,
            Rectangle backgroundBounds, Rectangle bgImageContainer,
            BorderPropertySet border) {
        if (!Configuration.isTrue("xr.renderer.draw.backgrounds", true)) {
            return;
        }

        setOpacity(style.getOpacity());

        FSColor backgroundColor = style.getBackgroundColor();

        boolean hasColor = backgroundColor != null && backgroundColor != FSRGBColor.TRANSPARENT;
        List<BackgroundLayer> layers = style.getBackgroundLayers().stream().filter(BackgroundLayer::hasImage).toList();

        if (!hasColor && layers.isEmpty()) {
            return;
        }

        // The lowest layer has nothing to blend with, unless there is a color behind it
        boolean blended = layers.stream()
                .limit(hasColor ? layers.size() : layers.size() - 1)
                .anyMatch(BackgroundLayer::isBlended);

        Runnable painter = () -> {
            Area borderBounds = new Area(BorderPainter.generateBorderBounds(backgroundBounds, border, false));

            Shape oldclip = getClip();
            if (oldclip != null) {
                // we need to respect the clip sent to us, get the intersection between the old and the new
                borderBounds.intersect(new Area(oldclip));
            }

            if (borderBounds.isEmpty()) {
                return;
            }

            if (hasColor) {
                setColor(backgroundColor);
                fill(borderBounds);
            }

            if (!layers.isEmpty()) {
                // the first layer is the closest to the user
                for (int i = layers.size() - 1; i >= 0; i--) {
                    setClip(borderBounds);
                    paintBackgroundLayer(c, style, layers.get(i), blended, backgroundBounds, bgImageContainer, border);
                }
                setClip(oldclip);
            }
        };

        // Opacity is applied to the whole background: lower layers should not show through the upper ones
        boolean translucent = style.getOpacity() < 1 && layers.size() + (hasColor ? 1 : 0) > 1;

        // An opaque color hides everything behind the element, so there is nothing to isolate the layers from
        boolean direct = supportsDirectBlending() && style.getOpacity() >= 1 && isOpaque(backgroundColor);

        if (translucent || blended && !direct) {
            paintIsolated(backgroundBounds, painter);
        } else {
            painter.run();
        }
    }

    private static boolean isOpaque(@Nullable FSColor color) {
        return color instanceof FSRGBColor rgb && rgb.getAlpha() >= 1;
    }

    private void paintBackgroundLayer(
            RenderingContext c, CalculatedStyle style, BackgroundLayer layer, boolean blended,
            Rectangle backgroundBounds, Rectangle bgImageContainer,
            @Nullable BorderPropertySet border) {
        IdentValue blendMode = blended ? layer.blendMode() : NORMAL;

        if (layer.isLinearGradient()) {
            // TODO: Is this the correct width to use?
            FSLinearGradient gradient = style.getLinearGradient(layer, c, bgImageContainer.width, bgImageContainer.height);
            setBlendMode(blendMode);
            drawLinearGradient(gradient,
                    backgroundBounds.x, backgroundBounds.y, backgroundBounds.width, backgroundBounds.height);
            setBlendMode(NORMAL);
            return;
        }

        T originalImage = getBackgroundImage(c, layer);
        if (originalImage == null || isEmpty(originalImage)) {
            return;
        }

        Rectangle container = layer.isFixed() ? c.getViewportRectangle() : bgImageContainer;
        T image = (T) scaleBackgroundImage(c, style, layer.size(), container, originalImage);

        // "background-size" can make the image empty: nothing to draw, and tiling would never end
        if (isEmpty(image)) {
            return;
        }

        setBlendMode(blendMode);
        paintBackgroundImage(c, style, layer, backgroundBounds, container, border, image);
        setBlendMode(NORMAL);
    }

    private static boolean isEmpty(FSImage image) {
        return image.getWidth() == 0 || image.getHeight() == 0;
    }

    private void paintBackgroundImage(
            RenderingContext c, CalculatedStyle style, BackgroundLayer layer,
            Rectangle backgroundBounds, Rectangle container,
            @Nullable BorderPropertySet border, T image) {
        int imageWidth = image.getWidth();
        int imageHeight = image.getHeight();

        int xoff = container.x + calcOffset(c, style, layer.position().getHorizontal(), container.width, imageWidth);
        int yoff = container.y + calcOffset(c, style, layer.position().getVertical(), container.height, imageHeight);

        if (border != null) {
            xoff += (int) border.left();
            yoff += (int) border.top();
        }

        boolean hrepeat = layer.isHorizontalRepeat();
        boolean vrepeat = layer.isVerticalRepeat();

        if (hrepeat) {
            xoff = adjustTo(backgroundBounds.x, xoff, imageWidth);
        }
        if (vrepeat) {
            yoff = adjustTo(backgroundBounds.y, yoff, imageHeight);
        }

        int right = backgroundBounds.x + backgroundBounds.width;
        int bottom = backgroundBounds.y + backgroundBounds.height;

        if (hrepeat && vrepeat) {
            paintTiles(image, xoff, yoff, right, bottom);
        } else if (new Rectangle(xoff, yoff, imageWidth, imageHeight).intersects(backgroundBounds)) {
            if (hrepeat) {
                paintHorizontalBand(image, xoff, yoff, right);
            } else if (vrepeat) {
                paintVerticalBand(image, xoff, yoff, bottom);
            } else {
                drawImage(image, xoff, yoff);
            }
        }
    }

    private int adjustTo(int target, int current, int imageDim) {
        int result = current;
        if (result > target) {
            while (result > target) {
                result -= imageDim;
            }
        } else if (result < target) {
            while (result < target) {
                result += imageDim;
            }
            if (result != target) {
                result -= imageDim;
            }
        }
        return result;
    }

    private void paintTiles(T image, int left, int top, int right, int bottom) {
        int width = image.getWidth();
        int height = image.getHeight();

        for (int x = left; x < right; x+= width) {
            for (int y = top; y < bottom; y+= height) {
                drawImage(image, x, y);
            }
        }
    }

    private void paintVerticalBand(T image, int left, int top, int bottom) {
        int height = image.getHeight();

        for (int y = top; y < bottom; y+= height) {
            drawImage(image, left, y);
        }
    }

    private void paintHorizontalBand(T image, int left, int top, int right) {
        int width = image.getWidth();

        for (int x = left; x < right; x+= width) {
            drawImage(image, x, top);
        }
    }

    private int calcOffset(CssContext c, CalculatedStyle style, PropertyValue value, float boundsDim, float imageDim) {
        if (value.getPrimitiveType() == CSSPrimitiveValue.CSS_PERCENTAGE) {
            float percent = value.getFloatValue() / 100.0f;
            return Math.round(boundsDim*percent - imageDim*percent);
        } else { /* it's a <length> */
            return (int)LengthValue.calcFloatProportionalValue(
                    style,
                    CSSName.BACKGROUND_POSITION,
                    value.getCssText(),
                    value.getFloatValue(),
                    value.getPrimitiveType(),
                    0,
                    c);
        }
    }

    @CheckReturnValue
    private FSImage scaleBackgroundImage(CssContext c, CalculatedStyle style, BackgroundSize backgroundSize, Rectangle backgroundContainer, FSImage image) {
        if (! backgroundSize.isBothAuto()) {
            if (backgroundSize.isCover() || backgroundSize.isContain()) {
                int testHeight = (int)((double)image.getHeight() * backgroundContainer.width / image.getWidth());
                if (backgroundSize.isContain()) {
                    if (testHeight > backgroundContainer.height) {
                        return image.scale(-1, backgroundContainer.height);
                    } else {
                        return image.scale(backgroundContainer.width, -1);
                    }
                } else if (backgroundSize.isCover()) {
                    if (testHeight > backgroundContainer.height) {
                        return image.scale(backgroundContainer.width, -1);
                    } else {
                        return image.scale(-1, backgroundContainer.height);
                    }
                }
            } else {
                int scaledWidth = calcBackgroundSizeLength(c, style, backgroundSize.getWidth(), backgroundContainer.width);
                int scaledHeight = calcBackgroundSizeLength(c, style, backgroundSize.getHeight(), backgroundContainer.height);

                return image.scale(scaledWidth, scaledHeight);
            }
        }
        return image;
    }

    private int calcBackgroundSizeLength(CssContext c, CalculatedStyle style, PropertyValue value, float boundsDim) {
        if (value.getPrimitiveType() == CSSPrimitiveValue.CSS_IDENT) { // 'auto'
            return -1;
        } else if (value.getPrimitiveType() == CSSPrimitiveValue.CSS_PERCENTAGE) {
            float percent = value.getFloatValue() / 100.0f;
            return Math.round(boundsDim*percent);
        } else {
            return (int)LengthValue.calcFloatProportionalValue(
                    style,
                    CSSName.BACKGROUND_SIZE,
                    value.getCssText(),
                    value.getFloatValue(),
                    value.getPrimitiveType(),
                    0,
                    c);
        }
    }

    /**
     * Gets the FontSpecification for this AbstractOutputDevice.
     *
     * @return current FontSpecification.
     */
    @Nullable
    @Override
    public FontSpecification getFontSpecification() {
        return _fontSpec;
    }

    /**
     * Sets the FontSpecification for this AbstractOutputDevice.
     *
     * @param fs current FontSpecification.
     */
    @Override
    public void setFontSpecification(@Nullable FontSpecification fs) {
        _fontSpec = fs;
    }
}
