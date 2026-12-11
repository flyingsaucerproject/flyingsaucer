package org.xhtmlrenderer.swing;

import org.junit.jupiter.api.Test;
import org.xhtmlrenderer.layout.SharedContext;
import org.xhtmlrenderer.resource.XMLResource;
import org.xhtmlrenderer.simple.extend.XhtmlNamespaceHandler;

import java.awt.Graphics2D;
import java.awt.image.BufferedImage;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The Swing layout path counts the pages a height or min-height of the root reaches
 * (<a href="https://github.com/flyingsaucerproject/flyingsaucer/issues/802">#802</a>). This covers the
 * {@link RootPanel#doDocumentLayout(Graphics)} call site that print mode uses.
 */
class RootPanelPrintPageTest {
    private static final String STYLE = "@page { size: A4; margin: 36pt; } body { margin: 0; font: 10pt/1 serif; }";

    /** The case of the issue: the root is 900pt high, the page holds 769.89pt. */
    @Test
    void aMinimumHeightOfTheRootAddsAPageInPrintMode() {
        assertThat(pageCount("html { min-height: 900pt; }")).isEqualTo(2);
    }

    @Test
    void aHeightOfTheRootAddsAPageInPrintMode() {
        assertThat(pageCount("html { height: 900pt; }")).isEqualTo(2);
    }

    /** A height which stays on the first page adds no page. */
    @Test
    void aHeightOfTheRootWhichFitsAddsNoPageInPrintMode() {
        assertThat(pageCount("html { min-height: 300pt; }")).isEqualTo(1);
    }

    private static int pageCount(String css) {
        RootPanel panel = new RootPanel(new SharedContext());
        panel.getSharedContext().setPrint(true);
        panel.setDocument(XMLResource.load(html(css)).getDocument(), null, new XhtmlNamespaceHandler());

        BufferedImage image = new BufferedImage(1, 1, BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = image.createGraphics();
        try {
            panel.doDocumentLayout(graphics);
        } finally {
            graphics.dispose();
        }
        return panel.getRootLayer().getPages().size();
    }

    private static String html(String css) {
        return "<html><head><style>" + STYLE + css + "</style></head>"
                + "<body><p style='margin: 0'>x</p></body></html>";
    }
}
