package org.xhtmlrenderer.pdf;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.rendering.PDFRenderer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Base64;

import static java.awt.Color.BLACK;
import static java.awt.Color.BLUE;
import static java.awt.Color.GREEN;
import static java.awt.Color.RED;
import static java.awt.Color.WHITE;
import static java.awt.image.BufferedImage.TYPE_INT_RGB;
import static org.apache.pdfbox.Loader.loadPDF;
import static org.assertj.core.api.Assertions.assertThat;

class BackgroundLayersTest {
    private static final Color BROWN = new Color(200, 100, 50);

    @Test
    void everyLayerHasItsOwnPositionAndSize() throws IOException {
        BufferedImage page = render("""
            background-color: lime;
            background-image: url(%s), url(%s);
            background-position: 0 0, 100%% 100%%;
            background-size: 50pt 50pt, 20pt 20pt;
            background-repeat: no-repeat;
            """.formatted(image(RED), image(BLUE)), "");

        assertThat(color(page, 45, 45)).isEqualTo(RED);
        assertThat(color(page, 90, 90)).isEqualTo(BLUE);
        assertThat(color(page, 70, 70)).isEqualTo(GREEN);
        assertThat(color(page, 150, 50)).isEqualTo(WHITE);
    }

    @Test
    void multiply() throws IOException {
        BufferedImage page = render("""
            background: url(%s) rgb(128, 64, 32);
            background-blend-mode: multiply;
            """.formatted(image(BROWN)), "");

        assertSimilar(color(page, 50, 50), new Color(100, 25, 6));
        assertThat(color(page, 150, 50)).isEqualTo(WHITE);
        assertThat(color(page, 50, 150)).isEqualTo(WHITE);
    }

    @Test
    void isNotBlendedWithContentBehindTheElement() throws IOException {
        BufferedImage page = render("""
            background-image: url(%s), url(%s);
            background-position: 0 0, 50pt 0;
            background-size: 100pt 100pt;
            background-repeat: no-repeat;
            background-blend-mode: multiply;
            """.formatted(image(BROWN), image(BROWN)), "background-color: lime");

        assertSimilar(color(page, 25, 50), BROWN);
        assertSimilar(color(page, 75, 50), new Color(157, 39, 10));
        assertThat(color(page, 150, 50)).isEqualTo(GREEN);
    }

    @Test
    void contentAfterBlendedLayersIsNotAffected() throws IOException {
        BufferedImage page = render("""
            opacity: 0.5;
            background: url(%s) rgb(128, 64, 32);
            background-blend-mode: multiply;
            """.formatted(image(BROWN)), "");

        assertSimilar(color(page, 50, 50), new Color(178, 140, 131));
        assertThat(color(page, 50, 110)).isEqualTo(BLUE);
    }

    @Test
    void svgIsBlendedAsWhole(@TempDir Path directory) throws IOException {
        Path svg = Files.writeString(directory.resolve("image.svg"), """
            <svg xmlns="http://www.w3.org/2000/svg" width="100" height="100">
              <rect width="100" height="100" fill="blue"/><rect width="100" height="50" fill="red"/>
            </svg>
            """);
        BufferedImage page = render("""
            background: url(%s) no-repeat rgb(200, 200, 200);
            background-size: 100pt 100pt;
            background-blend-mode: multiply;
            """.formatted(svg.toUri()), "");

        assertSimilar(color(page, 50, 25), new Color(200, 0, 0));
        assertSimilar(color(page, 50, 75), new Color(0, 0, 200));
    }

    @ParameterizedTest
    @CsvSource({"multiply, 200", "normal, 255"})
    void pdfIsBlendedAsWholeAndClipped(String blendMode, int expected, @TempDir Path directory) throws IOException {
        Path source = directory.resolve("source.pdf");
        try (PDDocument document = new PDDocument()) {
            PDPage page = new PDPage(new PDRectangle(150, 150));
            document.addPage(page);
            try (PDPageContentStream content = new PDPageContentStream(document, page)) {
                // the default color is black
                content.addRect(0, 0, 150, 150);
                content.fill();
                content.setNonStrokingColor(BLUE);
                content.addRect(0, 75, 150, 75);
                content.fill();
                content.setNonStrokingColor(RED);
                content.addRect(0, 110, 150, 40);
                content.fill();
            }
            document.save(source.toFile());
        }

        BufferedImage page = render("""
            background: url(%s) no-repeat rgb(200, 200, 200);
            background-size: 150pt 150pt;
            background-blend-mode: %s;
            """.formatted(source.toUri(), blendMode), "");

        assertSimilar(color(page, 50, 20), new Color(expected, 0, 0));
        assertSimilar(color(page, 50, 60), new Color(0, 0, expected));
        assertSimilar(color(page, 50, 90), BLACK);
        assertThat(color(page, 120, 50)).isEqualTo(WHITE);
        assertThat(color(page, 50, 130)).isEqualTo(WHITE);
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "background: url(%s), url(%s); opacity: 0.5",
        "background: url(%s), url(%s) lime; opacity: 0.5",
    })
    void lowerLayersDontShowThroughTheUpperOnes(String css) throws IOException {
        String layers = css.formatted(image(RED), image(BLUE));
        BufferedImage page = render(layers + "; } #after { " + layers.replace("; opacity", " !important; opacity"), "");

        assertSimilar(color(page, 50, 50), new Color(255, 127, 127));
        assertSimilar(color(page, 50, 110), new Color(255, 127, 127));
    }

    @Test
    void blendModeIsIgnoredInPdfA() throws IOException {
        ITextRenderer renderer = createRenderer("""
            background: url(%s) rgb(128, 64, 32);
            background-blend-mode: multiply;
            """.formatted(image(BROWN)), "");
        renderer.setPdfAConformance(PdfAConformance.PDF_A_1B);

        assertThat(color(render(renderer), 50, 50)).isEqualTo(BROWN);
    }

    private static BufferedImage render(String css, String bodyCss) throws IOException {
        return render(createRenderer(css, bodyCss));
    }

    private static ITextRenderer createRenderer(String css, String bodyCss) {
        return ITextRenderer.fromString("""
            <html><head><style>
              @page { size: 200pt 200pt; margin: 0 }
              html, body { margin: 0; height: 200pt }
              body { %s }
              #layers { width: 100pt; height: 100pt; %s }
              #after { width: 100pt; height: 20pt; background-color: blue }
            </style></head><body><div id="layers"></div><div id="after"></div></body></html>
            """.formatted(bodyCss, css));
    }

    private static BufferedImage render(ITextRenderer renderer) throws IOException {
        renderer.layout();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        renderer.createPDF(out);
        try (PDDocument document = loadPDF(out.toByteArray())) {
            return new PDFRenderer(document).renderImage(0);
        }
    }

    private static String image(Color color) throws IOException {
        BufferedImage image = new BufferedImage(10, 10, TYPE_INT_RGB);
        Graphics2D graphics = image.createGraphics();
        graphics.setColor(color);
        graphics.fillRect(0, 0, 10, 10);
        graphics.dispose();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(image, "png", out);
        return "data:image/png;base64," + Base64.getEncoder().encodeToString(out.toByteArray());
    }

    private static Color color(BufferedImage image, int x, int y) {
        return new Color(image.getRGB(x, y));
    }

    private static void assertSimilar(Color actual, Color expected) {
        assertThat(new int[]{actual.getRed(), actual.getGreen(), actual.getBlue()})
            .as("%s is similar to %s", actual, expected)
            .satisfies(rgb -> {
                assertThat(rgb[0]).isBetween(expected.getRed() - 2, expected.getRed() + 2);
                assertThat(rgb[1]).isBetween(expected.getGreen() - 2, expected.getGreen() + 2);
                assertThat(rgb[2]).isBetween(expected.getBlue() - 2, expected.getBlue() + 2);
            });
    }
}
