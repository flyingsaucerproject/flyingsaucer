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
package org.xhtmlrenderer.extend;

import org.jspecify.annotations.Nullable;
import org.xhtmlrenderer.css.constants.IdentValue;
import org.xhtmlrenderer.css.parser.FSColor;
import org.xhtmlrenderer.css.style.CalculatedStyle;
import org.xhtmlrenderer.css.style.derived.BorderPropertySet;
import org.xhtmlrenderer.css.style.derived.FSLinearGradient;
import org.xhtmlrenderer.css.value.FontSpecification;
import org.xhtmlrenderer.render.BlockBox;
import org.xhtmlrenderer.render.Box;
import org.xhtmlrenderer.render.FSFont;
import org.xhtmlrenderer.render.InlineLayoutBox;
import org.xhtmlrenderer.render.InlineText;
import org.xhtmlrenderer.render.LineBox;
import org.xhtmlrenderer.render.RenderingContext;
import org.xhtmlrenderer.render.TextDecoration;

import java.awt.*;

public interface OutputDevice<T extends FSImage, FontType extends FSFont> {
    void drawText(RenderingContext c, InlineText inlineText);
    void drawSelection(RenderingContext c, InlineText inlineText);

    void drawTextDecoration(RenderingContext c, LineBox lineBox);
    void drawTextDecoration(
            RenderingContext c, InlineLayoutBox iB, TextDecoration decoration);

    void paintBorder(RenderingContext c, Box box);
    void paintBorder(RenderingContext c, CalculatedStyle style,
                     Rectangle edge, int sides);
    void paintCollapsedBorder(
            RenderingContext c, BorderPropertySet border, Rectangle bounds, int side);

    void paintBackground(RenderingContext c, Box box);
    void paintBackground(
            RenderingContext c, CalculatedStyle style,
            Rectangle bounds, Rectangle bgImageContainer,
            BorderPropertySet border);

    void paintReplacedElement(RenderingContext c, BlockBox box);

    void drawDebugOutline(RenderingContext c, Box box, FSColor color);

    void setFont(FontType font);

    default void setFontSpecification(@Nullable FontSpecification fs) {
    }

    @Nullable
    default FontSpecification getFontSpecification() {
        return null;
    }

    void setColor(FSColor color);
    void setOpacity(float opacity);

    void drawRect(int x, int y, int width, int height);
    void drawOval(int x, int y, int width, int height);

    void drawBorderLine(Shape bounds, int side, int width, boolean solid);

    void drawImage(T image, int x, int y);
    void drawLinearGradient(FSLinearGradient gradient, int x, int y, int width, int height);

    void draw(Shape s);
    void fill(Shape s);
    void fillRect(int x, int y, int width, int height);
    void fillOval(int x, int y, int width, int height);

    void clip(Shape s);
    @Nullable
    Shape getClip();
    void setClip(Shape s);

    void translate(double tx, double ty);

    /**
     * Applies the box's CSS {@code transform}, if any, around subsequent paint calls for this box
     * and its descendants; must be paired with a matching {@link #popTransform()}. The default
     * no-op implementation means CSS {@code transform} only has a visual effect on backends that
     * override this (currently PDF output only).
     */
    default void pushTransform(RenderingContext c, Box box) {
    }

    /**
     * Restores the graphics state saved by the matching {@link #pushTransform(RenderingContext, Box)}.
     */
    default void popTransform() {
    }

    /**
     * Paints to an isolated group, so that blend modes don't involve anything painted earlier.
     * The group as a whole is painted with the current opacity.
     * Output devices that don't support blending just run the painter.
     */
    default void paintIsolated(Rectangle bounds, Runnable painter) {
        painter.run();
    }

    /**
     * Whether {@link #setBlendMode(IdentValue)} can also be used outside of {@link #paintIsolated(Rectangle, Runnable)}.
     * If yes, a background with an opaque color is painted directly, without an isolated group:
     * nothing behind the element is visible through such a color anyway.
     * <p>
     * Useful for devices that blend quickly (e.g. on GPU), but for which an intermediate image is expensive.
     */
    default boolean supportsDirectBlending() {
        return false;
    }

    /**
     * Sets how the following images and gradients are blended with what's already painted in the current group,
     * until the clip is changed. To be used only inside {@link #paintIsolated(Rectangle, Runnable)},
     * unless the device {@link #supportsDirectBlending() supports direct blending}.
     * Output devices that don't support blending ignore it.
     *
     * @param blendMode a value of "background-blend-mode"
     */
    default void setBlendMode(IdentValue blendMode) {
    }

    void setStroke(Stroke s);
    Stroke getStroke();

    @Nullable
    Object getRenderingHint(RenderingHints.Key key);

    void setRenderingHint(RenderingHints.Key key, Object value);

    boolean isSupportsSelection();

    boolean isSupportsCMYKColors();
}
