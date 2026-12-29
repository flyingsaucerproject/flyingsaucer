package org.xhtmlrenderer.swing;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.xhtmlrenderer.simple.XHTMLPanel;
import org.xhtmlrenderer.simple.extend.XhtmlNamespaceHandler;

import javax.swing.text.JTextComponent;
import java.awt.Graphics2D;
import java.awt.event.HierarchyEvent;
import java.awt.image.BufferedImage;
import java.util.Arrays;
import java.util.concurrent.atomic.AtomicInteger;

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
    @ValueSource(strings = {"Text", "<span>Text</span>", "<p>Text</p>", "Start<p>Text</p>End"})
    void insideMarkerReflowPreservesTheItemHoverStyle(String content) {
        String css = "ol { list-style-position: inside; }";
        String style = " { font-weight: bold; color: red; }";
        XHTMLPanel panel = panel(css + "li:hover" + style, content);
        int[] normal = paint(panel);
        int[] hovered = paint(panel(css + "li" + style, content));

        HoverListener listener = new HoverListener();
        listener.onMouseOver(panel, requireNonNull(panel.getSharedContext().getBoxById("item")));
        assertThat(mismatch(paint(panel), hovered)).isEqualTo(-1);
        listener.onMouseOver(panel, requireNonNull(panel.getSharedContext().getBoxById("away")));
        assertThat(mismatch(paint(panel), normal)).isEqualTo(-1);
    }

    @Test
    void bareTextAlsoChangesColorWithoutReflow() {
        XHTMLPanel panel = panel("li:hover { color: red; }");
        paint(panel);
        new HoverListener().onMouseOver(panel, requireNonNull(panel.getSharedContext().getBoxById("item")));
        assertThat(mismatch(paint(panel), paint(panel("li { color: red; }")))).isEqualTo(-1);
    }

    @ParameterizedTest
    @ValueSource(strings = {"inside", "outside"})
    void backgroundHoverPreservesFirstLineStyle(String position) {
        String css = "ol { list-style-position: " + position + "; }";
        String firstLine = "li::first-line { color: green; font-weight: bold; }";
        String background = " { background-color: yellow; }";
        XHTMLPanel panel = panel(css + firstLine + "li:hover" + background, "Alice");
        int[] normal = paint(panel);
        assertThat(mismatch(normal, paint(panel(css, "Alice")))).isNotNegative();

        HoverListener listener = new HoverListener();
        listener.onMouseOver(panel, requireNonNull(panel.getSharedContext().getBoxById("item")));
        assertThat(mismatch(paint(panel), paint(panel(css + firstLine + "li" + background, "Alice")))).isEqualTo(-1);
        listener.onMouseOver(panel, requireNonNull(panel.getSharedContext().getBoxById("away")));
        assertThat(mismatch(paint(panel), normal)).isEqualTo(-1);
    }

    @ParameterizedTest
    @ValueSource(strings = {"inside", "outside"})
    void ordinaryMarkerDoesNotClipTheSecondParagraph(String position) {
        String css = """
                ol { list-style-position: %s; height: 28px; }
                li { font-size: 16px; line-height: 20px; }
                li p { margin: 0; font-size: 12px; line-height: 14px; }
                #second { color: blue; }
                """.formatted(position);
        String items = "<li id='item'><p>A</p></li><li><p id='second'>B</p></li>";
        XHTMLPanel panel = panelWithItems(css + "ol { overflow: hidden; }", items);
        int[] clipped = paint(panel);
        var first = requireNonNull(panel.getSharedContext().getBoxById("item"));
        var second = requireNonNull(panel.getSharedContext().getBoxById("second"));
        assertThat(first.getHeight()).isEqualTo(14);
        assertThat(second.getAbsY() - first.getAbsY()).isEqualTo(14);
        assertThat(bluePixels(clipped)).isPositive().isEqualTo(bluePixels(paint(panelWithItems(css, items))));
    }

    private static long bluePixels(int[] pixels) {
        return Arrays.stream(pixels).filter(rgb -> (rgb & 255) > (rgb >> 16 & 255)).count();
    }

    @Test
    void reflowKeepsTheInputAttachedWithoutReloadingTheDocument() {
        var panel = new XHTMLPanel() {
            int loads;

            @Override
            protected void fireDocumentLoaded() {
                loads++;
                super.fireDocumentLoaded();
            }
        };
        panel.setDocumentFromString("""
                <html><head><style>
                  ol { list-style-position: inside; }
                  li:hover::marker { font-size: 4em; }
                </style></head><body>
                  <ol><li id="item">Item</li></ol>
                  <form><input type="text" /></form><p id="away">Guard</p>
                </body></html>
                """, null, new XhtmlNamespaceHandler());
        panel.setSize(400, 300);
        paint(panel);
        JTextComponent input = (JTextComponent) panel.getComponent(0);
        int y = input.getY();
        AtomicInteger parentChanges = new AtomicInteger();
        input.addHierarchyListener(event -> {
            if ((event.getChangeFlags() & HierarchyEvent.PARENT_CHANGED) != 0) {
                parentChanges.incrementAndGet();
            }
        });

        HoverListener listener = new HoverListener();
        listener.onMouseOver(panel, requireNonNull(panel.getSharedContext().getBoxById("item")));
        paint(panel);
        assertThat(parentChanges).hasValue(0);
        assertThat(panel.loads).isEqualTo(1);
        assertThat(input.getY()).isGreaterThan(y);
        listener.onMouseOver(panel, requireNonNull(panel.getSharedContext().getBoxById("away")));
        paint(panel);
        assertThat(parentChanges).hasValue(0);
        assertThat(panel.loads).isEqualTo(1);
        assertThat(input.getY()).isEqualTo(y);
    }

    @ParameterizedTest
    @ValueSource(strings = {"inside", "outside"})
    void firstLineFitsTheLargerMarker(String position) {
        XHTMLPanel panel = panel("li { font-size: 12px; line-height: 14px; list-style-position: " + position +
                "; } li::marker { font-size: 3em; }");
        paint(panel);
        var item = requireNonNull(panel.getSharedContext().getBoxById("item"));
        assertThat(item.getChild(0).getHeight()).isGreaterThanOrEqualTo(36);
    }

    @ParameterizedTest
    @CsvSource({"400, bolder, 700", "900, lighter, 700", "300, bolder, 400"})
    void relativeMarkerWeightMatchesTheAbsoluteWeight(int parent, String relative, int expected) {
        String css = "li { font-weight: " + parent + "; } li::marker { font-weight: %s; }";
        int[] actual = paint(panel(css.formatted(relative)));
        assertThat(mismatch(actual, paint(panel(css.formatted(expected))))).isEqualTo(-1);
    }

    private static XHTMLPanel panel(String rules) {
        return panel(rules, "MMMM MMMM MMMM MMMM");
    }

    private static XHTMLPanel panel(String rules, String content) {
        return panelWithItems(rules, "<li id='item'>" + content + "</li>");
    }

    private static XHTMLPanel panelWithItems(String rules, String items) {
        XHTMLPanel panel = new XHTMLPanel();
        panel.setDocumentFromString("""
                <html><head><style>
                  body { margin: 0; padding: 80px 0 0 155px; font: 16px serif; }
                  ol { margin: 0; padding: 0; }
                  li { line-height: 40px; }
                  %s
                </style></head>
                <body><ol id="list">%s</ol><p id="away">Guard</p></body></html>
                """.formatted(rules, items), null, new XhtmlNamespaceHandler());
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
