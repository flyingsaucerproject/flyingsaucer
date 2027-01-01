/*
 * {{{ header & license
 * Copyright (c) 2006 Wisconsin Court System
 * Copyright (c) 2009 Patrick Wright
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
package org.xhtmlrenderer.swing;

import com.google.errorprone.annotations.CheckReturnValue;
import org.jspecify.annotations.Nullable;
import org.xhtmlrenderer.extend.FSImage;
import org.xhtmlrenderer.extend.Size;
import org.xhtmlrenderer.util.ImageUtil;

import java.awt.*;
import java.awt.image.BufferedImage;
import java.util.LinkedHashMap;
import java.util.Map;

public abstract class AWTFSImage implements FSImage {

    /**
     * @deprecated Use {@link AWTFSImageFactory#createImage(Image)} instead
     */
    @Deprecated(forRemoval = true)
    @CheckReturnValue
    public static FSImage createImage(@Nullable Image img) {
        return AWTFSImageFactory.createImage(img);
    }

    protected AWTFSImage() {
    }

    public abstract BufferedImage getImage();


    static class NewAWTFSImage extends AWTFSImage {
        private final BufferedImage img;
        private final ScaledImages scaledImages = new ScaledImages();

        public NewAWTFSImage(BufferedImage img) {
            this.img = img;
        }

        @Override
        public int getWidth() {
            return img.getWidth(null);
        }

        @Override
        public int getHeight() {
            return img.getHeight(null);
        }

        @Override
        public BufferedImage getImage() {
            return img;
        }

        /**
         * Scaling is slow, and "background-size" requests it on every paint. So the last used sizes are remembered.
         */
        @CheckReturnValue
        @Override
        public AWTFSImage scale(int width, int height) {
            Size size = new Size(getWidth(), getHeight());
            Size targetSize = size.scale(width, height);
            if (targetSize.isEmpty()) {
                return new NullImage(targetSize);
            }
            if (!targetSize.equals(size)) {
                synchronized (scaledImages) {
                    return scaledImages.computeIfAbsent(targetSize, this::createScaledImage);
                }
            }
            return this;
        }

        private AWTFSImage createScaledImage(Size size) {
            return new NewAWTFSImage(ImageUtil.getScaledInstance(img, size.width(), size.height()));
        }
    }

    /**
     * Keeps only a few most recently used sizes: a new one may be needed on every step of resizing a window.
     */
    private static final class ScaledImages extends LinkedHashMap<Size, AWTFSImage> {
        private static final int CAPACITY = 4;

        private ScaledImages() {
            super(CAPACITY, 0.75f, true);
        }

        @Override
        protected boolean removeEldestEntry(Map.Entry<Size, AWTFSImage> eldest) {
            return size() > CAPACITY;
        }
    }

    /**
     * An image with nothing to paint: either missing, or scaled to zero width and/or height
     * (which is not possible with {@link BufferedImage}).
     */
    static final class NullImage extends AWTFSImage {
        static final BufferedImage EMPTY_IMAGE = ImageUtil.createTransparentImage(1, 1);

        private final Size size;

        NullImage(Size size) {
            this.size = size;
        }

        @Override
        public int getWidth() {
            return size.width();
        }

        @Override
        public int getHeight() {
            return size.height();
        }

        @CheckReturnValue
        @Override
        public NullImage scale(int width, int height) {
            return this;
        }

        @Override
        public BufferedImage getImage() {
            return EMPTY_IMAGE;
        }
    }
}
