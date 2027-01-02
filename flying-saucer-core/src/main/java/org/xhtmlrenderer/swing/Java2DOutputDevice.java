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
package org.xhtmlrenderer.swing;

import com.google.errorprone.annotations.CheckReturnValue;
import org.jspecify.annotations.Nullable;
import org.xhtmlrenderer.css.constants.IdentValue;
import org.xhtmlrenderer.css.parser.FSColor;
import org.xhtmlrenderer.css.parser.FSRGBColor;
import org.xhtmlrenderer.css.style.derived.FSLinearGradient;
import org.xhtmlrenderer.css.style.derived.FSLinearGradient.StopValue;
import org.xhtmlrenderer.extend.FSGlyphVector;
import org.xhtmlrenderer.extend.ReplacedElement;
import org.xhtmlrenderer.render.AbstractOutputDevice;
import org.xhtmlrenderer.render.BlockBox;
import org.xhtmlrenderer.render.FSFont;
import org.xhtmlrenderer.render.InlineLayoutBox;
import org.xhtmlrenderer.render.InlineText;
import org.xhtmlrenderer.render.JustificationInfo;
import org.xhtmlrenderer.render.RenderingContext;

import javax.swing.*;
import java.awt.AlphaComposite;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Image;
import java.awt.LinearGradientPaint;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.Stroke;
import java.awt.font.GlyphVector;
import java.awt.geom.AffineTransform;
import java.awt.geom.Point2D;
import java.awt.image.BufferedImage;
import java.util.List;

import static java.awt.image.BufferedImage.TYPE_INT_ARGB;
import static org.xhtmlrenderer.css.constants.IdentValue.MULTIPLY;

public class Java2DOutputDevice extends AbstractOutputDevice<AWTFSImage, AWTFSFont> {
    private static final int MAX_GROUP_PIXELS = 4 * 1024 * 1024;

    /** Temporarily replaced while painting an isolated group */
    private Graphics2D _graphics;

    public Java2DOutputDevice(Graphics2D graphics) {
        _graphics = graphics;
    }

    public Java2DOutputDevice(BufferedImage outputImage) {
        this(outputImage.createGraphics());
    }

    @Override
    public void drawSelection(RenderingContext c, InlineText inlineText) {
        if (inlineText.isSelected()) {
            InlineLayoutBox iB = inlineText.getParent();
            String text = inlineText.getSubstring();
            if (text != null && !text.isEmpty()) {
                FSFont font = iB.getStyle().getFSFont(c);
                FSGlyphVector glyphVector = c.getTextRenderer().getGlyphVector(
                        c.getOutputDevice(),
                        font,
                        inlineText.getSubstring());

                Rectangle start = c.getTextRenderer().getGlyphBounds(
                        c.getOutputDevice(),
                        font,
                        glyphVector,
                        inlineText.getSelectionStart(),
                        iB.getAbsX() + inlineText.getX(),
                        iB.getAbsY() + iB.getBaseline());

                Rectangle end = c.getTextRenderer().getGlyphBounds(
                        c.getOutputDevice(),
                        font,
                        glyphVector,
                        inlineText.getSelectionEnd() - 1,
                        iB.getAbsX() + inlineText.getX(),
                        iB.getAbsY() + iB.getBaseline());
                Graphics2D graphics = getGraphics();
                double scaleX = graphics.getTransform().getScaleX();
                boolean allSelected = text.length() == inlineText.getSelectionEnd() - inlineText.getSelectionStart();
                int startX = inlineText.getSelectionStart() == inlineText.getStart() ? iB.getAbsX() + inlineText.getX() : (int) Math.round(start.x / scaleX);
                int endX = allSelected ? startX + inlineText.getWidth() : (int) Math.round((end.x + end.width) / scaleX);
                _graphics.setColor(UIManager.getColor("TextArea.selectionBackground"));  // FIXME
                fillRect(
                        startX,
                        iB.getAbsY(),
                        endX - startX,
                        iB.getHeight());

                _graphics.setColor(Color.WHITE); // FIXME
                setFont((AWTFSFont) iB.getStyle().getFSFont(c));

                drawSelectedText(c, inlineText, iB, glyphVector);
            }
        }
    }

    private void drawSelectedText(RenderingContext c, InlineText inlineText, InlineLayoutBox iB, FSGlyphVector glyphVector) {
        GlyphVector vector = ((AWTFSGlyphVector)glyphVector).getGlyphVector();

        // We'd like to draw only the characters that are actually selected, but
        // unfortunately vector.getGlyphPixelBounds() doesn't give us accurate
        // results with the result that text can appear to jump around as it's
        // selected.  To work around this, we draw the whole string, but move
        // non-selected characters offscreen.
        for (int i = 0; i < inlineText.getSelectionStart(); i++) {
            vector.setGlyphPosition(i, new Point2D.Float(-100000, -100000));
        }
        for (int i = inlineText.getSelectionEnd(); i < inlineText.getSubstring().length(); i++) {
            vector.setGlyphPosition(i, new Point2D.Float(-100000, -100000));
        }
        JustificationInfo info = justificationInfo(c, inlineText);
        if (info != null) {
            String string = inlineText.getSubstring();
            float adjust = 0.0f;
            int end = Math.min(inlineText.getSelectionEnd(), vector.getNumGlyphs());
            for (int i = 0; i < end; i++) {
                char ch = string.charAt(i);
                if (i != 0 && i >= inlineText.getSelectionStart()) {
                    Point2D point = vector.getGlyphPosition(i);
                    vector.setGlyphPosition(
                            i, new Point2D.Double(point.getX() + adjust, point.getY()));
                }
                if (Character.isHighSurrogate(ch)) {
                    continue;
                }
                if (ch == ' ' || ch == '\u00a0' || ch == '\u3000') {
                    adjust += info.spaceAdjust();
                } else {
                    adjust += info.nonSpaceAdjust();
                }
            }
        }
        c.getTextRenderer().drawGlyphVector(
                c.getOutputDevice(),
                glyphVector,
                iB.getAbsX() + inlineText.getX(),
                iB.getAbsY() + iB.getBaseline());
    }

    @Override
    public void drawBorderLine(
            Shape bounds, int side, int lineWidth, boolean solid) {
       /* int x = bounds.x;
        int y = bounds.y;
        int w = bounds.width;
        int h = bounds.height;

        int adj = solid ? 1 : 0;

        if (side == BorderPainter.TOP) {
            drawLine(x, y + (int) (lineWidth / 2), x + w - adj, y + (int) (lineWidth / 2));
        } else if (side == BorderPainter.LEFT) {
            drawLine(x + (int) (lineWidth / 2), y, x + (int) (lineWidth / 2), y + h - adj);
        } else if (side == BorderPainter.RIGHT) {
            int offset = (int)(lineWidth / 2);
            if (lineWidth % 2 != 0) {
                offset += 1;
            }
            drawLine(x + w - offset, y, x + w - offset, y + h - adj);
        } else if (side == BorderPainter.BOTTOM) {
            int offset = (int)(lineWidth / 2);
            if (lineWidth % 2 != 0) {
                offset += 1;
            }
            drawLine(x, y + h - offset, x + w - adj, y + h - offset);
        }*/
        draw(bounds);
    }

    @Override
    public void paintReplacedElement(RenderingContext c, BlockBox box) {
        ReplacedElement replaced = box.getReplacedElement();
        if (replaced instanceof SwingReplacedElement swingReplacedElement) {
            Rectangle contentBounds = box.getContentAreaEdge(box.getAbsX(), box.getAbsY(), c);
            JComponent component = swingReplacedElement.getJComponent();
            RootPanel canvas = (RootPanel)c.getCanvas();
            CellRendererPane pane = canvas.getCellRendererPane();
            pane.paintComponent(_graphics, component, canvas, contentBounds.x,  contentBounds.y, contentBounds.width, contentBounds.height,true);
        } else if (replaced instanceof ImageReplacedElement imageReplacedElement) {
            Image image = imageReplacedElement.getImage();

            Point location = replaced.getLocation();
            _graphics.drawImage(
                    image, (int)location.getX(), (int)location.getY(), null);
        }
    }

    @Override
    public void setOpacity(float opacity) {
        _graphics.setComposite(opacity == 1 ?
            AlphaComposite.SrcOver :
            AlphaComposite.SrcOver.derive(opacity)
        );
	}


    @Override
    public void paintIsolated(Rectangle bounds, Runnable painter) {
        Shape clip = _graphics.getClip();
        AffineTransform transform = _graphics.getTransform();

        // in device pixels, to keep the quality on HiDPI screens
        Rectangle visibleBounds = clip == null ? bounds : bounds.intersection(clip.getBounds());
        Rectangle deviceBounds = transform.createTransformedShape(visibleBounds).getBounds();
        if (visibleBounds.isEmpty() || deviceBounds.isEmpty()) {
            return;
        }

        // Without a clip, the element can be much bigger than the drawing surface. Paint it by parts to save memory.
        int bandHeight = Math.max(1, MAX_GROUP_PIXELS / deviceBounds.width);
        int bottom = deviceBounds.y + deviceBounds.height;
        for (int y = deviceBounds.y; y < bottom; y += bandHeight) {
            paintGroup(new Rectangle(deviceBounds.x, y, deviceBounds.width, Math.min(bandHeight, bottom - y)), painter);
        }
    }

    private void paintGroup(Rectangle deviceBounds, Runnable painter) {
        Graphics2D target = _graphics;
        AffineTransform transform = target.getTransform();

        BufferedImage group = new BufferedImage(deviceBounds.width, deviceBounds.height, TYPE_INT_ARGB);
        Graphics2D groupGraphics = group.createGraphics();
        try {
            groupGraphics.setRenderingHints(target.getRenderingHints());
            groupGraphics.translate(-deviceBounds.x, -deviceBounds.y);
            groupGraphics.transform(transform);
            groupGraphics.setClip(target.getClip());
            _graphics = groupGraphics;
            painter.run();
        } finally {
            _graphics = target;
            groupGraphics.dispose();
        }

        target.setTransform(new AffineTransform());
        target.drawImage(group, deviceBounds.x, deviceBounds.y, null);
        target.setTransform(transform);
    }

    @Override
    public void setBlendMode(IdentValue blendMode) {
        if (blendMode == MULTIPLY) {
            _graphics.setComposite(MultiplyComposite.INSTANCE);
        } else if (_graphics.getComposite() == MultiplyComposite.INSTANCE) {
            _graphics.setComposite(AlphaComposite.SrcOver);
        }
    }

    @Override
    public void setColor(FSColor color) {
        switch (color) {
            case FSRGBColor rgb ->
                _graphics.setColor(new Color(rgb.getRed(), rgb.getGreen(), rgb.getBlue(), (int) (rgb.getAlpha() * 255)));
            default ->
                throw new RuntimeException("internal error: unsupported color class " + color.getClass().getName());
        }
    }

    @Override
    protected void drawLine(int x1, int y1, int x2, int y2) {
        _graphics.drawLine(x1, y1, x2, y2);
    }

    @Override
    public void drawRect(int x, int y, int width, int height) {
        _graphics.drawRect(x, y, width, height);
    }

    @Override
    public void fillRect(int x, int y, int width, int height) {
        _graphics.fillRect(x, y, width, height);
    }

    @Override
    public void setClip(Shape s) {
        _graphics.setClip(s);
    }

    @Nullable
    @CheckReturnValue
    @Override
    public Shape getClip() {
        return _graphics.getClip();
    }
@Override
    public void clip(Shape s) {
        _graphics.clip(s);
    }

    @Override
    public void translate(double tx, double ty) {
        _graphics.translate(tx, ty);
    }

    public Graphics2D getGraphics() {
        return _graphics;
    }

    @Override
    public void drawOval(int x, int y, int width, int height) {
        _graphics.drawOval(x, y, width, height);
    }

    @Override
    public void fillOval(int x, int y, int width, int height) {
        _graphics.fillOval(x, y, width, height);
    }

    @Nullable
    @CheckReturnValue
    @Override
    public Object getRenderingHint(RenderingHints.Key key) {
        return _graphics.getRenderingHint(key);
    }

    @Override
    public void setRenderingHint(RenderingHints.Key key, Object value) {
        _graphics.setRenderingHint(key, value);
    }

    @Override
    public void setFont(AWTFSFont font) {
        _graphics.setFont(font.font());
    }

    @Override
    public void setStroke(Stroke s) {
        _graphics.setStroke(s);
    }

    @Override
    public Stroke getStroke() {
        return _graphics.getStroke();
    }

    @Override
    public void fill(Shape s) {
        _graphics.fill(s);
    }

    @Override
    public void draw(Shape s) {
        _graphics.draw(s);
    }

    @Override
    public void drawImage(AWTFSImage image, int x, int y) {
        _graphics.drawImage(image.getImage(), x, y, null);
    }

    @Override
    public boolean isSupportsSelection() {
        return true;
    }

    @Override
    public boolean isSupportsCMYKColors() {
        return true;
    }

	@Override
	public void drawLinearGradient(FSLinearGradient gradient, int x, int y, int width, int height) {
        List<StopValue> stopPoints = gradient.getStopPoints();
        float[] fractions = new float[stopPoints.size()];
		Color[] colors = new Color[stopPoints.size()];

		float range = stopPoints.get(stopPoints.size() - 1).getLength() - stopPoints.get(0).getLength();

		int i = 0;
		for (StopValue pt : stopPoints)
		{
	        if (pt.getColor() instanceof FSRGBColor rgb) {
                colors[i] = new Color(rgb.getRed(), rgb.getGreen(), rgb.getBlue(), Math.round(rgb.getAlpha() * 255));
	        } else {
	            throw new RuntimeException("internal error: unsupported color class " + pt.getColor().getClass().getName());
	        }

	        if (range != 0)
	        	fractions[i] = pt.getLength() / range;

	        i++;
		}

        LinearGradientPaint paint = new LinearGradientPaint(
                gradient.getStartX() + x, gradient.getStartY() + y,
                gradient.getEndX() + x, gradient.getEndY() + y, fractions, colors);
		_graphics.setPaint(paint);
		_graphics.fillRect(x, y, width, height);
		_graphics.setPaint(null);
	}
}
