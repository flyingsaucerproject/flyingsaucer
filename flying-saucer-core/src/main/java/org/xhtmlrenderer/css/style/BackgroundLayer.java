package org.xhtmlrenderer.css.style;

import org.xhtmlrenderer.css.constants.IdentValue;
import org.xhtmlrenderer.css.style.derived.FunctionValue;

import static org.xhtmlrenderer.util.GeneralUtil.ciEquals;

/**
 * One of (possibly multiple) background images of an element
 *
 * @param image "none", URI or a function
 */
public record BackgroundLayer(
        FSDerivedValue image,
        IdentValue repeat,
        IdentValue attachment,
        BackgroundPosition position,
        BackgroundSize size,
        IdentValue blendMode
) {
    public boolean hasImage() {
        return image != IdentValue.NONE;
    }

    public boolean isLinearGradient() {
        return image instanceof FunctionValue function && ciEquals(function.getFunction().getName(), "linear-gradient");
    }

    public boolean isFixed() {
        return attachment == IdentValue.FIXED;
    }

    public boolean isHorizontalRepeat() {
        return repeat == IdentValue.REPEAT_X || repeat == IdentValue.REPEAT;
    }

    public boolean isVerticalRepeat() {
        return repeat == IdentValue.REPEAT_Y || repeat == IdentValue.REPEAT;
    }

    public boolean isBlended() {
        return blendMode != IdentValue.NORMAL;
    }
}
