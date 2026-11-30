package org.xhtmlrenderer.simple;

import org.junit.jupiter.api.Test;
import org.w3c.dom.Document;
import org.xhtmlrenderer.render.PageBox;
import org.xhtmlrenderer.resource.XMLResource;

import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.StringReader;
import java.util.List;

import static java.awt.image.BufferedImage.TYPE_INT_ARGB;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * The print view of Swing trims the pages as the PDF renderer does: a margin at the end of the document adds no page
 * (<a href="https://github.com/flyingsaucerproject/flyingsaucer/issues/322">#322</a>).
 */
class TrailingMarginPrintPageTest {
    private static final String STYLE = "@page { size: A4; margin: 36pt; } body { margin: 0; font: 10pt/1 serif; }";

    @Test
    void aBottomMarginWhichDoesNotFitAddsNoPage() {
        assertThat(pages("<div style='height: 700pt'></div><p style='margin: 0 0 100pt'>The last line</p>")).hasSize(1);
    }

    @Test
    void aBottomPaddingWhichDoesNotFitAddsAPage() {
        assertThat(pages("<div style='height: 700pt'></div><p style='margin: 0; padding-bottom: 100pt'>The last line</p>"))
                .hasSize(2);
    }

    /** Lays the document out for print, as {@link XHTMLPrintable} does. */
    private static List<PageBox> pages(String body) {
        String html = "<html xmlns='http://www.w3.org/1999/xhtml'><head><style>" + STYLE + "</style></head><body>" +
                body + "</body></html>";
        Document document = XMLResource.load(new StringReader(html)).getDocument();
        Graphics2DRenderer renderer = new Graphics2DRenderer(document, "file:/");
        renderer.getSharedContext().setPrint(true);
        renderer.getSharedContext().setInteractive(false);
        renderer.getSharedContext().setDPI(72.0f);
        Graphics2D graphics = new BufferedImage(10, 10, TYPE_INT_ARGB).createGraphics();
        try {
            renderer.layout(graphics, null);
        } finally {
            graphics.dispose();
        }
        return renderer.getPanel().getRootLayer().getPages();
    }
}
