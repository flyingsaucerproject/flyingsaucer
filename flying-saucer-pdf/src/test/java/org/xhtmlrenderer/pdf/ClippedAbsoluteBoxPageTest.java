package org.xhtmlrenderer.pdf;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** An absolute box that overflow: hidden of its containing block clips adds no page (#826). */
class ClippedAbsoluteBoxPageTest {
    private static String html(String overflow) {
        return """
            <html xmlns="http://www.w3.org/1999/xhtml">
              <head>
                <style>
                  @page { size: A4; margin: 0 }
                  html, body { margin: 0; height: 100% }
                  .page { height: 100%; position: relative; OVERFLOW }
                  .child { position: absolute; top: 1100px; width: 100px; height: 40px; background: #c00 }
                </style>
              </head>
              <body><div class="page"><div class="child"></div></div></body>
            </html>
            """.replace("OVERFLOW", overflow);
    }

    private static int pages(String html) {
        ITextRenderer renderer = new ITextRenderer();
        renderer.setDocumentFromString(html);
        renderer.layout();
        return renderer.getRootBox().getLayer().getPages().size();
    }

    @Test
    void clippedAbsoluteBoxAddsNoPage() {
        assertThat(pages(html("overflow: hidden"))).isEqualTo(1);
    }

    @Test
    void staticOverflowBlockDoesNotClipAbsoluteBox() {
        assertThat(pages(html("overflow: hidden").replace("position: relative", "position: static"))).isEqualTo(2);
    }

    @Test
    void transformedOverflowBlockClipsAbsoluteBox() {
        assertThat(pages(html("overflow: hidden; transform: translate(0, 0)").replace("position: relative", "position: static")))
                .isEqualTo(1);
    }

    @Test
    void unclippedAbsoluteBoxAddsPage() {
        assertThat(pages(html(""))).isEqualTo(2);
    }
}
