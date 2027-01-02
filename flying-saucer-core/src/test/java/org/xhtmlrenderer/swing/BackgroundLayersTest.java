package org.xhtmlrenderer.swing;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.xhtmlrenderer.css.parser.FSRGBColor;
import org.xhtmlrenderer.render.RenderingContext;
import org.xhtmlrenderer.simple.Graphics2DRenderer;
import org.xhtmlrenderer.simple.XHTMLPanel;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.IntStream;

import static java.awt.Color.BLUE;
import static java.awt.Color.GREEN;
import static java.awt.Color.RED;
import static java.awt.Color.WHITE;
import static java.awt.image.BufferedImage.TYPE_INT_ARGB;
import static java.awt.image.BufferedImage.TYPE_INT_RGB;
import static org.assertj.core.api.Assertions.assertThat;
import static org.xhtmlrenderer.util.ImageUtil.withGraphics;

class BackgroundLayersTest {
    private static final int SIZE = 40;
    private static final Color BROWN = new Color(200, 100, 50);

    @TempDir
    private Path dir;

    @BeforeEach
    void createImages() throws IOException {
        createImage("red.png", RED);
        createImage("blue.png", BLUE);
        createImage("brown.png", BROWN);
        createImage("transparent.png", new Color(0, 0, 0, 0));
    }

    @Test
    void everyLayerHasItsOwnPosition() throws IOException {
        BufferedImage image = render("""
            background-color: lime;
            background-image: url(red.png), url(blue.png);
            background-position: 0 0, 100% 100%;
            background-repeat: no-repeat;
            """);

        assertThat(color(image, 5, 5)).isEqualTo(RED);
        assertThat(color(image, 35, 35)).isEqualTo(BLUE);
        assertThat(color(image, 35, 5)).isEqualTo(GREEN);
    }

    @Test
    void everyLayerHasItsOwnSizeAndRepeat() throws IOException {
        BufferedImage image = render("""
            background-image: url(red.png), url(blue.png);
            background-size: 20px 20px, cover;
            background-repeat: repeat-x, no-repeat;
            """);

        assertThat(color(image, 5, 15)).isEqualTo(RED);
        assertThat(color(image, 35, 15)).isEqualTo(RED);
        assertThat(color(image, 5, 25)).isEqualTo(BLUE);
        assertThat(color(image, 35, 35)).isEqualTo(BLUE);
    }

    @Test
    void firstLayerIsOnTop() throws IOException {
        assertThat(color(render("background-image: url(red.png), url(blue.png)"), 5, 5)).isEqualTo(RED);
        assertThat(color(render("background-image: url(transparent.png), url(blue.png)"), 5, 5)).isEqualTo(BLUE);
        assertThat(color(render("background-image: none, url(blue.png)"), 5, 5)).isEqualTo(BLUE);
        assertThat(color(render("background-image: url(missing.png), linear-gradient(to right, blue, blue)"), 15, 15)).isEqualTo(BLUE);
    }

    @Test
    void shorthand() throws IOException {
        BufferedImage image = render("background: url(red.png) no-repeat, url(blue.png) repeat-x bottom lime");

        assertThat(color(image, 5, 5)).isEqualTo(RED);
        assertThat(color(image, 35, 5)).isEqualTo(GREEN);
        assertThat(color(image, 35, 35)).isEqualTo(BLUE);
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "background-color: rgb(128, 64, 32); background-image: url(brown.png)",
        "background-image: url(brown.png), linear-gradient(to right, rgb(128, 64, 32), rgb(128, 64, 32))",
        "background-image: linear-gradient(to right, rgb(128, 64, 32), rgb(128, 64, 32)), url(brown.png)",
    })
    void multiply(String css) throws IOException {
        assertThat(color(render(css + "; background-blend-mode: multiply"), 5, 5)).isEqualTo(new Color(100, 25, 6));
    }

    @Test
    void onlyLayersWithBlendModeAreBlended() throws IOException {
        assertThat(color(render("""
            background-color: rgb(128, 64, 32);
            background-image: url(transparent.png), url(brown.png);
            background-blend-mode: multiply, normal;
            """), 5, 5)).isEqualTo(BROWN);
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "background-image: url(brown.png)",
        "background-image: none, url(brown.png)",
        "background-image: url(transparent.png), url(brown.png)",
    })
    void isNotBlendedWithContentBehindTheElement(String css) throws IOException {
        assertThat(color(render(css + "; background-blend-mode: multiply", "background-color: lime"), 5, 5)).isEqualTo(BROWN);
    }

    @Test
    void opacityIsAppliedToBlendedLayersAsWhole() throws IOException {
        Color color = color(render("""
            opacity: 0.5;
            background-color: rgb(128, 64, 32);
            background-image: url(brown.png);
            background-blend-mode: multiply;
            """), 5, 5);

        // (100, 25, 6) over white
        assertThat(color.getRed()).isBetween(176, 179);
        assertThat(color.getGreen()).isBetween(139, 141);
        assertThat(color.getBlue()).isBetween(129, 131);
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "background-image: url(red.png), url(blue.png)",
        "background: url(red.png) blue",
    })
    void lowerLayersDontShowThroughTheUpperOnes(String css) throws IOException {
        Color color = color(render(css + "; opacity: 0.5"), 5, 5);

        assertThat(color.getRed()).isEqualTo(255);
        assertThat(color.getGreen()).isBetween(126, 129);
        assertThat(color.getBlue()).isBetween(126, 129);
    }

    @Test
    void htmlWithoutImagesInLayersUsesBackgroundOfBody() throws IOException {
        BufferedImage image = render("width: 10px", "width: 10px; background-color: lime", "background-image: none, none");

        assertThat(color(image, 35, 5)).isEqualTo(GREEN);
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
        "background-color: rgb(128, 64, 32)               | 0",
        "background-color: rgb(128, 64, 32); width: 0     | 0",
        "background-color: rgb(128, 64, 32); opacity: 0.5 | 1",
        "background-color: rgba(128, 64, 32, 0.5)         | 1",
        "background-color: transparent                    | 1",
    })
    void directBlendingIsUsedOnlyOverOpaqueColor(String css, int expectedGroups) throws IOException {
        String page = createBlendedPage(css);
        AtomicInteger groups = new AtomicInteger();

        BufferedImage direct = renderWithDevice(page, true, groups);
        assertThat(groups).hasValue(expectedGroups);

        BufferedImage isolated = renderWithDevice(page, false, groups);
        assertThat(pixels(direct)).isEqualTo(pixels(isolated));
    }

    /**
     * Edges of rounded corners are semi-transparent because of antialiasing, so they are blended with the content behind
     */
    @Test
    void directBlendingAffectsOnlyEdgesOfRoundedCorners() throws IOException {
        String page = createBlendedPage("background-color: rgb(128, 64, 32); border-radius: 15px");

        BufferedImage direct = renderWithDevice(page, true, new AtomicInteger());
        BufferedImage isolated = renderWithDevice(page, false, new AtomicInteger());

        for (int y = 0; y < SIZE; y++) {
            for (int x = 0; x < SIZE; x++) {
                if (!isOnRoundedEdge(x, y, 15)) {
                    assertThat(color(direct, x, y)).as("pixel %s,%s", x, y).isEqualTo(color(isolated, x, y));
                }
            }
        }
    }

    private static boolean isOnRoundedEdge(int x, int y, int radius) {
        double dx = radius - Math.min(x + 0.5, SIZE - x - 0.5);
        double dy = radius - Math.min(y + 0.5, SIZE - y - 0.5);
        return dx > 0 && dy > 0 && Math.abs(Math.hypot(dx, dy) - radius) < 1;
    }

    private String createBlendedPage(String css) throws IOException {
        return createPage("""
            background-image: url(brown.png), linear-gradient(to right, white, blue);
            background-blend-mode: multiply;
            """ + css, "background-color: lime", "");
    }

    private static BufferedImage renderWithDevice(String page, boolean directBlending, AtomicInteger groups) {
        XHTMLPanel panel = new XHTMLPanel() {
            @Override
            public RenderingContext newRenderingContext(Graphics2D g) {
                RenderingContext c = super.newRenderingContext(g);
                return getSharedContext().newRenderingContextInstance(new Java2DOutputDevice(g) {
                    @Override
                    public boolean supportsDirectBlending() {
                        return directBlending;
                    }

                    @Override
                    public void paintIsolated(Rectangle bounds, Runnable painter) {
                        groups.incrementAndGet();
                        super.paintIsolated(bounds, painter);
                    }
                }, c.getFontContext(), getRootLayer(), 0);
            }
        };
        panel.setInteractive(false);
        panel.setSize(SIZE, SIZE);
        panel.setDocument(page);
        BufferedImage image = new BufferedImage(SIZE, SIZE, TYPE_INT_RGB);
        withGraphics(image, g -> {
            g.setClip(0, 0, SIZE, SIZE);
            panel.doDocumentLayout(g);
            panel.paintComponent(g);
        });
        return image;
    }

    private static int[] pixels(BufferedImage image) {
        return image.getRGB(0, 0, SIZE, SIZE, null, 0, SIZE);
    }

    @Test
    void hugeBlendedElementIsPaintedByParts() {
        BufferedImage image = new BufferedImage(1000, 10_000, TYPE_INT_RGB);
        Java2DOutputDevice device = new Java2DOutputDevice(image);
        AtomicInteger parts = new AtomicInteger();

        device.paintIsolated(new Rectangle(0, 0, 1000, 10_000), () -> {
            parts.incrementAndGet();
            device.setColor(new FSRGBColor(200, 100, 50));
            device.fillRect(0, 0, 1000, 10_000);
        });

        assertThat(parts).hasValue(3);
        assertThat(IntStream.range(0, 10_000).mapToObj(y -> color(image, 500, y))).containsOnly(BROWN);
    }

    @Test
    void blendedLayersOnHiDpiScreen() throws IOException {
        Graphics2DRenderer renderer = new Graphics2DRenderer(createPage("""
            background: url(brown.png) no-repeat 20px 20px rgb(128, 64, 32);
            background-blend-mode: multiply;
            """, "", ""));
        BufferedImage image = new BufferedImage(2 * SIZE, 2 * SIZE, TYPE_INT_RGB);
        withGraphics(image, g -> {
            g.setColor(WHITE);
            g.fillRect(0, 0, 2 * SIZE, 2 * SIZE);
            g.scale(2, 2);
            g.setClip(0, 0, SIZE, SIZE);
            renderer.layout(g, new Dimension(SIZE, SIZE));
            renderer.render(g);
        });

        assertThat(color(image, 38, 38)).isEqualTo(new Color(128, 64, 32));
        assertThat(color(image, 42, 42)).isEqualTo(new Color(100, 25, 6));
        assertThat(color(image, 58, 58)).isEqualTo(new Color(100, 25, 6));
        assertThat(color(image, 62, 62)).isEqualTo(new Color(128, 64, 32));
    }

    private void createImage(String name, Color color) throws IOException {
        BufferedImage image = new BufferedImage(10, 10, TYPE_INT_ARGB);
        Graphics2D graphics = image.createGraphics();
        graphics.setColor(color);
        graphics.fillRect(0, 0, 10, 10);
        graphics.dispose();
        ImageIO.write(image, "png", dir.resolve(name).toFile());
    }

    private BufferedImage render(String css) throws IOException {
        return render(css, "");
    }

    private BufferedImage render(String css, String bodyCss) throws IOException {
        return render(css, bodyCss, "");
    }

    private BufferedImage render(String css, String bodyCss, String htmlCss) throws IOException {
        return Graphics2DRenderer.renderToImage(createPage(css, bodyCss, htmlCss), SIZE, SIZE);
    }

    private String createPage(String css, String bodyCss, String htmlCss) throws IOException {
        return Files.writeString(dir.resolve("page.xhtml"), """
            <html xmlns="http://www.w3.org/1999/xhtml">
              <head><style>
                html, body { margin: 0; padding: 0 }
                html { %s }
                body { %s }
                div { width: 40px; height: 40px; %s }
              </style></head>
              <body><div></div></body>
            </html>
            """.formatted(htmlCss, bodyCss, css)).toUri().toString();
    }

    private static Color color(BufferedImage image, int x, int y) {
        return new Color(image.getRGB(x, y));
    }
}
