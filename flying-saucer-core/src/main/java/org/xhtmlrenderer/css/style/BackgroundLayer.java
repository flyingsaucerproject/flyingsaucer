package org.xhtmlrenderer.css.style;

import org.xhtmlrenderer.css.constants.IdentValue;
import org.xhtmlrenderer.css.style.derived.FunctionValue;

import static org.xhtmlrenderer.css.constants.IdentValue.FIXED;
import static org.xhtmlrenderer.css.constants.IdentValue.NONE;
import static org.xhtmlrenderer.css.constants.IdentValue.NORMAL;
import static org.xhtmlrenderer.css.constants.IdentValue.REPEAT;
import static org.xhtmlrenderer.css.constants.IdentValue.REPEAT_X;
import static org.xhtmlrenderer.css.constants.IdentValue.REPEAT_Y;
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
        return image != NONE;
    }

    public boolean isLinearGradient() {
        return image instanceof FunctionValue function && ciEquals(function.getFunction().getName(), "linear-gradient");
    }

    public boolean isFixed() {
        return attachment == FIXED;
    }

    public boolean isHorizontalRepeat() {
        return repeat == REPEAT_X || repeat == REPEAT;
    }

    public boolean isVerticalRepeat() {
        return repeat == REPEAT_Y || repeat == REPEAT;
    }

    public boolean isBlended() {
        return blendMode != NORMAL;
    }
}
