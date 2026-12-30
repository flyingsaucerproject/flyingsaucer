package org.xhtmlrenderer.swing;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.xhtmlrenderer.context.AWTFontResolver;
import org.xhtmlrenderer.css.value.FontSpecification;
import org.xhtmlrenderer.layout.SharedContext;
import org.xhtmlrenderer.render.BlockBox;
import org.xhtmlrenderer.render.FSFont;
import org.xhtmlrenderer.resource.XMLResource;
import org.xhtmlrenderer.simple.XHTMLPanel;
import org.xhtmlrenderer.simple.extend.XhtmlNamespaceHandler;

import javax.swing.text.JTextComponent;
import java.awt.Graphics2D;
import java.awt.event.HierarchyEvent;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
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

    @Test
    void insideMarkerTracksRelativeWeightWhenTheListIsHovered() {
        String css = """
                body { font-size: 32px; font-weight: 400; text-align: left; }
                ol { font-weight: bolder; }
                ol:hover { font-weight: lighter; }
                li { list-style-position: inside; font-weight: inherit; }
                li::marker { font-weight: inherit; }
                """;
        XHTMLPanel reference = panel(css.replace(":hover", ""), "Alice");
        // The two faces may have equal advances. Check the font used to measure the number too.
        var renderer = new Java2DTextRenderer() {
            boolean bold;
            int advance;

            @Override
            public int getWidth(Java2DFontContext context, AWTFSFont font, String text) {
                int width = super.getWidth(context, font, text);
                if (text.strip().equals("1.")) {
                    bold = font.font().isBold();
                    advance = width;
                }
                return width;
            }
        };
        SharedContext screen = reference.getSharedContext();
        var context = new SharedContext(new NaiveUserAgent(), new AWTFontResolver(),
                new SwingReplacedElementFactory(), renderer, screen.getDPI(), screen.getDotsPerPixel());
        context.setPrint(false);
        context.setInteractive(true);
        XHTMLPanel panel = panelWithItems(new XHTMLPanel() {
            @Override
            public SharedContext getSharedContext() {
                return context;
            }
        }, css, "<li id='item'>Alice</li>");
        int[] normal = paint(panel);
        int[] hovered = paint(reference);
        assertThat(renderer.bold).isTrue();

        HoverListener listener = new HoverListener();
        for (String target : new String[]{"list", "away"}) {
            listener.onMouseOver(panel, requireNonNull(panel.getSharedContext().getBoxById(target)));
            int[] pixels = paint(panel);
            boolean onList = target.equals("list");
            var item = (BlockBox) requireNonNull(panel.getSharedContext().getBoxById("item"));
            var marker = requireNonNull(item.getMarkerData());
            assertThat(renderer.bold).isEqualTo(!onList);
            assertThat(marker.getLayoutWidth()).isEqualTo(renderer.advance);
            assertThat(requireNonNull(marker.getReferenceLine()).getX()).isEqualTo(renderer.advance);
            assertThat(mismatch(pixels, onList ? hovered : normal)).isEqualTo(-1);
        }
    }

    @ParameterizedTest
    @CsvSource({
            "inside, Alice, ''",
            "outside, Alice, li::marker { font-weight: bold; }",
            "inside, <p>Alice</p>, ''",
            "outside, Start<p>Middle</p>End, ''",
            "inside, Alice, li::first-line { font-style: italic; }"
    })
    void resizePreservesBareTextColorDuringAndAfterHover(String position, String content, String extra) {
        String css = "ol { list-style-position: " + position + "; }" + extra;
        XHTMLPanel panel = panel(css + "li:hover { color: red; }", content);
        XHTMLPanel hovered = panel(css + "li { color: red; }", content);
        int width = panel.getWidth();
        int[] normal = paint(panel);
        int[] red = paint(hovered);
        assertThat(mismatch(normal, red)).isNotNegative();
        var initial = panel.getLayoutContext();
        HoverListener listener = new HoverListener();
        listener.onMouseOver(panel, requireNonNull(panel.getSharedContext().getBoxById("item")));
        assertThat(mismatch(paint(panel), red)).isEqualTo(-1);
        assertThat(panel.getLayoutContext()).isSameAs(initial);

        // Rebuild the lines at a different width without sending another mouse event.
        assertThat(mismatch(resize(panel, 330), resize(hovered, 330))).isEqualTo(-1);
        var resized = panel.getLayoutContext();
        assertThat(resized).isNotSameAs(initial);
        listener.onMouseOver(panel, requireNonNull(panel.getSharedContext().getBoxById("away")));
        assertThat(mismatch(paint(panel), resize(panel(css, content), 330))).isEqualTo(-1);
        assertThat(panel.getLayoutContext()).isSameAs(resized);
        assertThat(mismatch(resize(panel, width), normal)).isEqualTo(-1);
        assertThat(panel.getLayoutContext()).isNotSameAs(resized);
    }

    @ParameterizedTest
    @ValueSource(strings = {"one\ttwo", "one\ntwo"})
    void colorHoverPreservesCapitalizationAcrossCollapsedWhitespace(String content) {
        String css = "li { white-space: normal; text-transform: capitalize; }";
        String red = css + "li { color: red; }";
        for (boolean held : new boolean[]{true, false}) {
            XHTMLPanel panel = panel(css + "li:hover { color: red; }", content);
            int[] normal = paint(panel);
            var initial = panel.getLayoutContext();
            HoverListener listener = new HoverListener();
            listener.onMouseOver(panel, requireNonNull(panel.getSharedContext().getBoxById("item")));
            assertThat(mismatch(paint(panel), paint(panel(red, content)))).isEqualTo(-1);
            if (!held) {
                listener.onMouseOver(panel, requireNonNull(panel.getSharedContext().getBoxById("away")));
                assertThat(mismatch(paint(panel), normal)).isEqualTo(-1);
            }
            assertThat(panel.getLayoutContext()).isSameAs(initial);
            XHTMLPanel expected = panel(held ? red : css, content);
            assertThat(mismatch(resize(panel, 330), resize(expected, 330))).isEqualTo(-1);
            assertThat(panel.getLayoutContext()).isNotSameAs(initial);
        }
    }

    @Test
    void resizingOnHoverKeepsTheLineWithinTheListAndRestoresItsWidth() {
        String css = "ol { display: inline-block; vertical-align: top; } li { list-style-position: outside; }";
        String rule = " { color: red; letter-spacing: 4px; }";
        XHTMLPanel panel = panel(css + "li:hover" + rule, "Meadow");
        int width = panel.getWidth();
        int[] normal = paint(panel);
        XHTMLPanel cold = panel(css, "Meadow");
        int[] narrow = resize(cold, 330);
        XHTMLPanel spaced = panel(css + "li" + rule, "Meadow");
        resize(spaced, 330);
        var coldItem = requireNonNull(cold.getSharedContext().getBoxById("item"));
        var spacedItem = requireNonNull(spaced.getSharedContext().getBoxById("item"));
        assertThat(spacedItem.getContentWidth()).isGreaterThan(coldItem.getContentWidth());

        HoverListener listener = new HoverListener();
        listener.onMouseOver(panel, requireNonNull(panel.getSharedContext().getBoxById("item")));
        assertThat(mismatch(paint(panel), normal)).isNotNegative();
        resize(panel, 330);
        var item = requireNonNull(panel.getSharedContext().getBoxById("item"));
        assertThat(item.getChild(0).getContentWidth()).isLessThanOrEqualTo(item.getContentWidth());

        listener.onMouseOver(panel, requireNonNull(panel.getSharedContext().getBoxById("away")));
        assertThat(mismatch(paint(panel), narrow)).isEqualTo(-1);
        item = requireNonNull(panel.getSharedContext().getBoxById("item"));
        assertThat(item.getContentWidth()).isEqualTo(coldItem.getContentWidth());
        assertThat(item.getChild(0).getContentWidth()).isEqualTo(coldItem.getChild(0).getContentWidth());
        assertThat(mismatch(resize(panel, width), normal)).isEqualTo(-1);
    }

    @ParameterizedTest
    @CsvSource({
            "Alice<p>Tail</p>, #006000, item, li:hover { color: red; }",
            "Start<p>Middle</p>End, blue, item, li:hover { background-color: yellow; }",
            "<p id=\"hit\">Alice</p>, #006000, hit, p#hit:hover { color: red; }",
            "<p id=\"hit\">Alice<br/>Second</p>, #006000, hit, p#hit:hover { color: red; }"
    })
    void firstLineColorSurvivesHoverAndResizeInChildBlocks(String content, String color, String target, String rule) {
        for (String position : new String[]{"inside", "outside"}) {
            String css = "ol { list-style-position: " + position + "; } li p { margin: 0; color: black; }";
            String styled = css + "li::first-line { color: " + color + "; }";
            XHTMLPanel panel = panel(styled + rule, content);
            XHTMLPanel hovered = panel(styled + rule.replace(":hover", ""), content);
            int width = panel.getWidth();
            int[] normal = paint(panel);
            assertThat(mismatch(normal, paint(panel(css, content)))).isNotNegative();

            var initial = panel.getLayoutContext();
            var owner = requireNonNull(panel.getSharedContext().getBoxById(target));
            HoverListener listener = new HoverListener();
            listener.onMouseOver(panel, owner);
            assertThat(panel.isHover(owner.getElement())).isTrue();
            assertThat(mismatch(paint(panel), paint(hovered))).as("enter, %s", position).isEqualTo(-1);
            assertThat(panel.getLayoutContext()).isSameAs(initial);
            assertThat(mismatch(resize(panel, 330), resize(hovered, 330))).isEqualTo(-1);

            var resized = panel.getLayoutContext();
            assertThat(resized).isNotSameAs(initial);
            listener.onMouseOver(panel, requireNonNull(panel.getSharedContext().getBoxById("away")));
            assertThat(panel.isHover(owner.getElement())).isFalse();
            assertThat(mismatch(paint(panel), resize(panel(styled, content), 330))).as("exit, %s", position).isEqualTo(-1);
            assertThat(panel.getLayoutContext()).isSameAs(resized);
            assertThat(mismatch(resize(panel, width), normal)).isEqualTo(-1);
        }
    }

    @ParameterizedTest
    @CsvSource({
            "Tag, Alice, #006000, color: red",
            "X, Tail, blue, background-color: yellow"
    })
    void firstLineColorAfterAnInlineBlockSurvivesResize(String tag, String word, String color, String change) {
        for (String position : new String[]{"inside", "outside"}) {
            String css = "ol { list-style-position: " + position + "; } .tag { display: inline-block; width: 30px; }";
            String prefix = "<span class='tag'>" + tag + "</span>";
            String colorRule = " { color: " + color + "; }";
            String hoverRule = " { " + change + "; }";
            XHTMLPanel panel = panel(css + "li::first-line" + colorRule + "li:hover" + hoverRule, prefix + word);

            // Color both words explicitly so the reference does not depend on ::first-line.
            String reference = prefix + "<span>" + word + "</span>";
            XHTMLPanel cold = panel(css + "span" + colorRule, reference);
            XHTMLPanel hot = panel(css + "span" + colorRule + "li" + hoverRule, reference);
            int width = panel.getWidth();
            int[] normal = paint(cold);
            int[] hovered = paint(hot);
            assertThat(mismatch(normal, paint(panel(css + ".tag" + colorRule, reference)))).isNotNegative();
            assertThat(mismatch(normal, hovered)).isNotNegative();
            assertThat(mismatch(paint(panel), normal)).as("initial, %s", position).isEqualTo(-1);

            HoverListener listener = new HoverListener();
            listener.onMouseOver(panel, requireNonNull(panel.getSharedContext().getBoxById("item")));
            assertThat(mismatch(paint(panel), hovered)).as("enter, %s", position).isEqualTo(-1);
            assertThat(mismatch(resize(panel, 330), resize(hot, 330))).as("resize, %s", position).isEqualTo(-1);
            listener.onMouseOver(panel, requireNonNull(panel.getSharedContext().getBoxById("away")));
            assertThat(mismatch(paint(panel), resize(cold, 330))).as("exit, %s", position).isEqualTo(-1);
            assertThat(mismatch(resize(panel, width), normal)).as("restore, %s", position).isEqualTo(-1);
        }
    }

    private static int[] resize(XHTMLPanel panel, int width) {
        panel.setSize(width, panel.getHeight());
        panel.doLayout();
        return paint(panel);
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

    @ParameterizedTest
    @ValueSource(strings = {"<p>Text</p>", "Start<p>Text</p>End"})
    void bareTextInChildBlocksChangesColorWithoutReflow(String content) {
        assertHoverMatchesStatic(content, "li:hover { color: red; }", "item", false);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "<p><span>Sibling</span></p><ol><li>Text</li></ol>",
            "<ol><li>Text<ul><li><span>Nested</span></li></ul></li></ol>"
    })
    void markerReflowPreservesSiblingAndNestedStyles(String content) {
        assertHoverMatchesStatic("<div id='wrap'>" + content + "</div>", """
                p, ul { margin: 0; }
                div:hover { font-weight: bold; }
                div:hover > ol > li::marker { font-size: 4em; }
                """, "wrap", true);
    }

    @Test
    void markerReflowPreservesBackgroundInsideInlineBlock() {
        assertHoverMatchesStatic("Label <span><em>Text</em></span>", """
                span { display: inline-block; }
                li:hover em { background-color: green; }
                li:hover::marker { font-size: 4em; }
                """, "item", true);
    }

    @ParameterizedTest
    @CsvSource({"inline-block, inline", "inline, inline-block"})
    void markerReflowRebuildsChangedInlineBoxes(String initial, String hovered) {
        assertHoverMatchesStatic("Label <span>Text</span>", """
                span { display: %s; width: 100px; background-color: green; }
                li:hover span { display: %s; }
                li:hover::marker { font-size: 4em; }
                """.formatted(initial, hovered), "item", true);
    }

    @ParameterizedTest
    @CsvSource({
            "li, Label <span>Text</span>",
            "b, Label <span>Text</span> <b>One</b> <b>Two</b>",
            "b, <p>Label <span>Text</span> <b>One</b></p>",
            "b, Label <span>Text</span> <b>One</b><ol><li><b>Two</b></li><li><b>Three</b></li></ol>"
    })
    void markerReflowKeepsCountersOfRebuiltContent(String numbered, String content) {
        assertHoverMatchesStatic(content, """
                #list { counter-reset: item 2; }
                ol ol { counter-reset: item; }
                li { counter-increment: item; }
                b { counter-increment: word; }
                %s::before { content: counters(item, ".") "/" counter(word) " "; }
                #item:hover span { display: none; }
                #item:hover::marker { font-size: 4em; }
                """.formatted(numbered), "item", true);
    }

    @ParameterizedTest
    @CsvSource({
            "inside, Label <span>Tail</span>",
            "outside, Label <span>Tail</span>",
            "inside, Label<p><span><em>Tail</em></span></p>"
    })
    void markerReflowRestoresHiddenTextOnEveryExit(String position, String content) {
        String css = "ol { list-style-position: " + position + "; } span { color: blue; }";
        String rules = """
                li:hover::marker { font-size: 4em; }
                li:hover span { display: none; }
                li:hover em { color: red; }
                """;
        int[] shown = paint(panel(css, content));
        int[] hidden = paint(panel(css + rules.replace(":hover", ""), content));
        assertThat(bluePixels(shown)).isPositive();
        assertThat(bluePixels(hidden)).isZero();

        XHTMLPanel panel = panel(css + rules, content);
        assertThat(mismatch(paint(panel), shown)).isEqualTo(-1);
        HoverListener listener = new HoverListener();
        for (int i = 0; i < 2; i++) {
            listener.onMouseOver(panel, requireNonNull(panel.getSharedContext().getBoxById("item")));
            assertThat(mismatch(paint(panel), hidden)).isEqualTo(-1);
            listener.onMouseOver(panel, requireNonNull(panel.getSharedContext().getBoxById("away")));
            assertThat(mismatch(paint(panel), shown)).isEqualTo(-1);
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"inside", "outside"})
    void bareFirstLineInheritsHoverColorWithoutLosingItalics(String position) {
        assertHoverMatchesStatic("Alice", """
                li { list-style-position: %s; }
                li::first-line { font-style: italic; }
                li:hover { color: red; }
                """.formatted(position), "item", false);
    }

    private static void assertHoverMatchesStatic(String content, String rules, String target, boolean reflow) {
        String css = "ol { list-style-position: inside; }" + rules;
        XHTMLPanel panel = panel(css, content);
        int[] normal = paint(panel);
        int[] hovered = paint(panel(css.replace(":hover", ""), content));
        assertThat(mismatch(normal, hovered)).isNotNegative();
        var layout = panel.getLayoutContext();
        HoverListener listener = new HoverListener();
        listener.onMouseOver(panel, requireNonNull(panel.getSharedContext().getBoxById(target)));
        assertThat(mismatch(paint(panel), hovered)).isEqualTo(-1);
        assertThat(panel.getLayoutContext() != layout).isEqualTo(reflow);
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

    @ParameterizedTest
    @CsvSource({"400, bolder, bolder, 900", "900, lighter, lighter, 400",
            "900, lighter, inherit, 700", "lighter, inherit, bolder, 400"})
    void markerWeightResolvesEachRelativeDeclarationOnce(String parent, String item, String marker, String expected) {
        String html = """
                <html><head><style>
                  ol { font-weight: %s; }
                  li { font-weight: %s; }
                  li::marker { font-size: 31px; font-weight: %s; }
                </style></head><body><ol><li>A</li></ol></body></html>
                """.formatted(parent, item, marker);
        // The same physical face can serve both 700 and 900. Check the weight sent to Swing.
        var weights = new ArrayList<String>();
        var resolver = new AWTFontResolver() {
            @Override
            public FSFont resolveFont(SharedContext context, FontSpecification spec) {
                if (spec.size() == 31) {
                    weights.add(spec.fontWeight().toString());
                }
                return super.resolveFont(context, spec);
            }
        };
        var context = new SharedContext(new NaiveUserAgent(), resolver, new SwingReplacedElementFactory(),
                new Java2DTextRenderer(), 96, 1);
        context.setPrint(false);
        RootPanel panel = new RootPanel(context);
        panel.setSize(400, 300);
        panel.setDocument(XMLResource.load(html).getDocument(), null, new XhtmlNamespaceHandler());
        Graphics2D graphics = new BufferedImage(1, 1, TYPE_INT_RGB).createGraphics();
        try {
            panel.doDocumentLayout(graphics);
        } finally {
            graphics.dispose();
        }
        assertThat(weights).containsOnly(expected);
    }

    private static XHTMLPanel panel(String rules) {
        return panel(rules, "MMMM MMMM MMMM MMMM");
    }

    private static XHTMLPanel panel(String rules, String content) {
        return panelWithItems(rules, "<li id='item'>" + content + "</li>");
    }

    private static XHTMLPanel panelWithItems(String rules, String items) {
        XHTMLPanel panel = new XHTMLPanel();
        return panelWithItems(panel, rules, items);
    }

    private static XHTMLPanel panelWithItems(XHTMLPanel panel, String rules, String items) {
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
