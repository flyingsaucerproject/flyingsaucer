package org.xhtmlrenderer.swing;

import java.awt.Composite;
import java.awt.CompositeContext;
import java.awt.RenderingHints;
import java.awt.image.ColorModel;
import java.awt.image.Raster;
import java.awt.image.WritableRaster;

/**
 * Implements blend mode "multiply":
 * see <a href="https://www.w3.org/TR/compositing-1/#blendingmultiply">Compositing and Blending</a>
 */
final class MultiplyComposite implements Composite {
    static final MultiplyComposite INSTANCE = new MultiplyComposite();

    private MultiplyComposite() {
    }

    @Override
    public CompositeContext createContext(ColorModel srcColorModel, ColorModel dstColorModel, RenderingHints hints) {
        return new Context(srcColorModel, dstColorModel);
    }

    private record Context(ColorModel srcColorModel, ColorModel dstColorModel) implements CompositeContext {
        @Override
        public void dispose() {
        }

        @Override
        public void compose(Raster src, Raster dstIn, WritableRaster dstOut) {
            int width = Math.min(src.getWidth(), Math.min(dstIn.getWidth(), dstOut.getWidth()));
            int height = Math.min(src.getHeight(), Math.min(dstIn.getHeight(), dstOut.getHeight()));
            Object srcPixel = null;
            Object dstPixel = null;

            for (int y = 0; y < height; y++) {
                for (int x = 0; x < width; x++) {
                    srcPixel = src.getDataElements(src.getMinX() + x, src.getMinY() + y, srcPixel);
                    dstPixel = dstIn.getDataElements(dstIn.getMinX() + x, dstIn.getMinY() + y, dstPixel);
                    int result = multiply(srcColorModel.getRGB(srcPixel), dstColorModel.getRGB(dstPixel));
                    dstPixel = dstColorModel.getDataElements(result, dstPixel);
                    dstOut.setDataElements(dstOut.getMinX() + x, dstOut.getMinY() + y, dstPixel);
                }
            }
        }
    }

    /**
     * @param src non-premultiplied ARGB color of the upper layer
     * @param dst non-premultiplied ARGB color of the lower layer
     */
    static int multiply(int src, int dst) {
        float srcAlpha = (src >>> 24) / 255f;
        float dstAlpha = (dst >>> 24) / 255f;
        float alpha = srcAlpha + dstAlpha * (1 - srcAlpha);
        if (alpha == 0) {
            return 0;
        }

        int result = Math.round(alpha * 255) << 24;
        for (int shift = 0; shift <= 16; shift += 8) {
            float s = ((src >> shift) & 0xff) / 255f;
            float d = ((dst >> shift) & 0xff) / 255f;
            float premultiplied = srcAlpha * (1 - dstAlpha) * s + srcAlpha * dstAlpha * s * d + (1 - srcAlpha) * dstAlpha * d;
            result |= Math.min(255, Math.round(premultiplied / alpha * 255)) << shift;
        }
        return result;
    }
}
