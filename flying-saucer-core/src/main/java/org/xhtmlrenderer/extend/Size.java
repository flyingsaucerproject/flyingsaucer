package org.xhtmlrenderer.extend;

import com.google.errorprone.annotations.CheckReturnValue;

public record Size(int width, int height) {

    /**
     * @param width  target width, or -1 to calculate it from the height preserving the aspect ratio
     * @param height target height, or -1 to calculate it from the width preserving the aspect ratio
     * @return the target size. It's {@link #isEmpty() empty} if any of the given dimensions is zero.
     */
    @CheckReturnValue
    public Size scale(int width, int height) {
        if (width == -1 && height == -1) {
            return this;
        }
        return new Size(
            width == -1 ? proportional(this.width, height, this.height) : width,
            height == -1 ? proportional(this.height, width, this.width) : height
        );
    }

    /**
     * @return true if there is nothing to paint
     */
    public boolean isEmpty() {
        return width == 0 || height == 0;
    }

    /**
     * A very thin image doesn't disappear when scaled down: the result is at least 1, unless something is zero.
     */
    private static int proportional(int dimension, int targetOther, int other) {
        if (dimension == 0 || targetOther == 0 || other == 0) {
            return 0;
        }
        return Math.max(1, (int) (dimension * ((double) targetOther / other)));
    }
}
