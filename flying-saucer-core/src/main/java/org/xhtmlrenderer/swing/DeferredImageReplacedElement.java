/*
 * {{{ header & license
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

import org.xhtmlrenderer.extend.Size;
import org.xhtmlrenderer.resource.ImageResource;
import org.xhtmlrenderer.util.ImageUtil;
import org.xhtmlrenderer.util.XRLog;

import javax.swing.*;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.util.logging.Level;


/**
 * An DeferredImageReplacedElement is a {@link org.xhtmlrenderer.extend.ReplacedElement} that contains a {@link java.awt.Image}
 * which by default is simply a transparent image scaled to the size provided to the constructor. The DeferredImageReplacedElement
 * also has a reference to an ImageResource which points to the image which will be returned for this replaced element.
 * That Image may be loaded some time after this DeferredImageReplacedElement is created. Calling getImage() on
 * instances of DeferredImageReplacedElement will return either the original dummy image, or the actual image
 * loaded into the ImageResource.
 */
public class DeferredImageReplacedElement implements ImageReplacedElement {
    private Point _location = new Point(0, 0);

    private final RepaintListener repaintListener;
    /** Size of the placeholder shown until the image is loaded */
    private final Size placeholderSize;
    /** Requested size of the loaded image; -1 means "not specified, preserve the aspect ratio", 0 is replaced by 1 */
    private final int requestedWidth;
    private final int requestedHeight;

    private final boolean _doScaleImage;
    private boolean _loaded;
    private final ImageResource _imageResource;
    private Image _image;

    /**
     * Creates a new ImageReplacedElement and scales it to the size specified if either width or height has a valid
     * value (values are greater than -1), otherwise original size is preserved. The idea is that the image was loaded at
     * a certain size (that's the Image instance here) and that at the time we create the ImageReplacedElement
     * we have a target W/H we want to use.
     */
    public DeferredImageReplacedElement(ImageResource imageResource, RepaintListener repaintListener, int w, int h) {
        this._imageResource = imageResource;
        _loaded = false;
        this.repaintListener = repaintListener;
        _doScaleImage = w != -1 || h != -1;
        placeholderSize = new Size(Math.max(1, w), Math.max(1, h));
        requestedWidth = w == -1 ? -1 : placeholderSize.width();
        requestedHeight = h == -1 ? -1 : placeholderSize.height();
        _image = ImageUtil.createCompatibleBufferedImage(placeholderSize);
    }

    @Override
    public int getIntrinsicHeight() {
        return  _loaded ? _image.getHeight(null) : placeholderSize.height();
    }

    @Override
    public int getIntrinsicWidth() {
        return _loaded ? _image.getWidth(null) : placeholderSize.width();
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
     * The image we're replacing.
     */
    @Override
    public Image getImage() {
        if (!_loaded && _imageResource.isLoaded()) {
            BufferedImage image = ((AWTFSImage) _imageResource.getImage()).getImage();
            if (_doScaleImage) {
                Size size = new Size(image.getWidth(), image.getHeight()).scale(requestedWidth, requestedHeight);
                image = ImageUtil.getScaledInstance(image, size.width(), size.height());
            }
            _image = image;
            _loaded = true;
            XRLog.load(Level.FINE, "Icon: replaced image " + _imageResource.getImageUri() + ", repaint requested");
            SwingUtilities.invokeLater(() -> repaintListener.repaintRequested(_doScaleImage));

        }

        return _image;
    }
}
