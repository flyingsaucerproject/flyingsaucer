package org.xhtmlrenderer.swing;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.xhtmlrenderer.simple.XHTMLPanel;
import org.xhtmlrenderer.simple.extend.XhtmlNamespaceHandler;

import java.awt.Graphics2D;
import java.awt.image.BufferedImage;

import static java.awt.image.BufferedImage.TYPE_INT_RGB;
import static java.util.Arrays.mismatch;
import static java.util.Objects.requireNonNull;
import static org.assertj.core.api.Assertions.assertThat;

class ListMarkerFontTest {
    @ParameterizedTest
    @CsvSource({
            "outside, item, li:hover::marker",
            "inside, item, li:hover::marker",
            "inside, list, ol:hover li::marker"
    })
    void hoverMatchesLayoutWithTheSameMarkerFont(String position, String target, String selector) {
        String css = "li { list-style-position: " + position + "; }";
        XHTMLPanel panel = panel(css + selector + " { font-size: 4em; }");
        int[] normal = paint(panel);
        int[] enlarged = paint(panel(css + "li::marker { font-size: 4em; }"));
        assertThat(mismatch(normal, enlarged)).isNotNegative();

        HoverListener listener = new HoverListener();
        for (int i = 0; i < 2; i++) {
            listener.onMouseOver(panel, requireNonNull(panel.getSharedContext().getBoxById(target)));
            assertThat(mismatch(paint(panel), enlarged)).isEqualTo(-1);
            listener.onMouseOver(panel, requireNonNull(panel.getSharedContext().getBoxById("away")));
            assertThat(mismatch(paint(panel), normal)).isEqualTo(-1);
        }
    }

    @ParameterizedTest
    @CsvSource({"400, bolder, 700", "900, lighter, 700", "300, bolder, 400"})
    void relativeMarkerWeightMatchesTheAbsoluteWeight(int parent, String relative, int expected) {
        String css = "li { font-weight: " + parent + "; } li::marker { font-weight: %s; }";
        int[] actual = paint(panel(css.formatted(relative)));
        assertThat(mismatch(actual, paint(panel(css.formatted(expected))))).isEqualTo(-1);
    }

    private static XHTMLPanel panel(String rules) {
        XHTMLPanel panel = new XHTMLPanel();
        panel.setDocumentFromString("""
                <html><head><style>
                  body { margin: 0; padding: 80px 0 0 155px; font: 16px serif; }
                  ol { margin: 0; padding: 0; }
                  li { line-height: 40px; }
                  %s
                </style></head>
                <body><ol id="list"><li id="item">MMMM MMMM MMMM MMMM</li></ol><p id="away">Guard</p></body></html>
                """.formatted(rules), null, new XhtmlNamespaceHandler());
        panel.setSize(395, 300);
        return panel;
    }

    private static int[] paint(XHTMLPanel panel) {
        BufferedImage image = new BufferedImage(panel.getWidth(), panel.getHeight(), TYPE_INT_RGB);
        Graphics2D g = image.createGraphics();
        try {
            panel.paint(g);
        } finally {
            g.dispose();
        }
        return image.getRGB(0, 0, image.getWidth(), image.getHeight(), null, 0, image.getWidth());
    }
}
