/*
 * {{{ header & license
 * Copyright (c) 2007 Wisconsin Court System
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
package org.xhtmlrenderer.swing;

import org.xhtmlrenderer.extend.ReplacedElement;
import org.xhtmlrenderer.extend.Size;
import org.xhtmlrenderer.util.Configuration;
import org.xhtmlrenderer.util.ImageUtil;

import java.awt.*;
import java.awt.image.BufferedImage;

import static org.xhtmlrenderer.swing.AWTFSImage.NullImage.EMPTY_IMAGE;

/**
 * An ImageReplacedElement is a {@link ReplacedElement} that contains a {@link Image}. It's used as a
 * container for images included within XML being rendered. The image contained is immutable.
 */
public class InstantImageReplacedElement implements ImageReplacedElement {
    private final Image _image;
    private final Size targetSize;

    private Point _location = new Point(0, 0);

    protected Image image() {
        return _image;
    }

    /**
     * Creates a new ImageReplacedElement and scales it to the size specified if either width or height has a valid
     * value (values are greater than -1), otherwise original size is preserved. Zero means that nothing is painted.
     * The idea is that the image was loaded at
     * a certain size (that's the Image instance here) and that at the time we create the ImageReplacedElement
     * we have a target W/H we want to use.
     *
     * @param image An image.
     * @param targetWidth The width we'd like the image to have, in pixels.
     * @param targetHeight The height we'd like the image to have, in pixels.
     */
    public InstantImageReplacedElement(final Image image, final int targetWidth, final int targetHeight) {
        Size size = new Size(image.getWidth(null), image.getHeight(null));
        targetSize = size.scale(targetWidth, targetHeight);

        if (targetSize.isEmpty()) {
            _image = EMPTY_IMAGE;
        } else if (targetSize.equals(size)) {
            _image = image;
        } else if (image instanceof BufferedImage bufferedImage) {
            _image = ImageUtil.getScaledInstance(bufferedImage, targetSize.width(), targetSize.height());
        } else {
            String scalingType = Configuration.valueFor("xr.image.scale", "HIGH").trim();
            boolean smooth = scalingType.equalsIgnoreCase("HIGH") || scalingType.equalsIgnoreCase("MID");
            _image = image.getScaledInstance(targetSize.width(), targetSize.height(), smooth ? Image.SCALE_SMOOTH : Image.SCALE_FAST);
        }
    }

    @Override
    public int getIntrinsicHeight() {
        return targetSize.isEmpty() ? targetSize.height() : _image.getHeight(null);
    }

    @Override
    public int getIntrinsicWidth() {
        return targetSize.isEmpty() ? targetSize.width() : _image.getWidth(null);
    }

    @Override
    public Point getLocation() {
        return _location;
    }

    @Override
    public void setLocation(int x, int y) {
        _location = new Point(x, y);
    }

    /**
     * The image we're replacing
     */
    @Override
    public Image getImage() {
        return _image;
    }
}
