package org.xhtmlrenderer.pdf;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.rendering.PDFRenderer;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;

import static java.awt.Color.BLUE;
import static java.awt.Color.RED;
import static java.awt.Color.WHITE;
import static org.apache.pdfbox.Loader.loadPDF;
import static org.assertj.core.api.Assertions.assertThat;

class PDFAsImageTest {
    @ParameterizedTest
    @CsvSource({"0, 1", "90, 1", "180, 1", "270, 1", "0, 0.5", "90, 0.5"})
    void embeddedPageFitsItsBox(int rotation, double scale, @TempDir Path directory) throws IOException {
        Path source = directory.resolve("source.pdf");
        BufferedImage expected = createPage(source, rotation);

        ITextRenderer renderer = ITextRenderer.fromString("""
            <html><head><style>
                @page { size: 220pt 160pt; margin: 40pt 50pt; }
                body { margin: 0; }
                div { transform: scale(%s); transform-origin: 0 0; }
                img { display: block; width: 120pt; height: 80pt; }
            </style></head><body><div><img src="%s"/></div></body></html>
            """.formatted(scale, source.toUri()));
        renderer.layout();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        renderer.createPDF(out);

        try (PDDocument result = loadPDF(out.toByteArray())) {
            BufferedImage image = new PDFRenderer(result).renderImage(0);
            int width = (int) (120 * scale);
            int height = (int) (80 * scale);
            BufferedImage embedded = image.getSubimage(50, 40, width, height);
            assertThat(corners(embedded)).isEqualTo(corners(expected));
            assertThat(image.getRGB(55, 35)).isEqualTo(WHITE.getRGB());
            assertThat(image.getRGB(55 + width, 45)).isEqualTo(WHITE.getRGB());
        }
    }

    @ParameterizedTest
    @CsvSource({
        "width: 10px, true",
        "width: 0, false",
        "width: 0; height: 10px, false",
    })
    void thinPageIsPaintedUnlessItsSizeIsZero(String css, boolean painted, @TempDir Path directory) throws IOException {
        Path source = directory.resolve("thin.pdf");
        try (PDDocument document = new PDDocument()) {
            document.addPage(new PDPage(new PDRectangle(1000, 1)));
            document.save(source.toFile());
        }

        ITextRenderer renderer = ITextRenderer.fromString(
            "<html><body><img src='%s' style='border: 1px solid red; %s'/></body></html>".formatted(source.toUri(), css));
        renderer.layout();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        renderer.createPDF(out);

        try (PDDocument result = loadPDF(out.toByteArray())) {
            assertThat(result.getPage(0).getResources().getXObjectNames().iterator().hasNext()).isEqualTo(painted);
        }
    }

    private static List<Color> corners(BufferedImage image) {
        int right = image.getWidth() - 5;
        int bottom = image.getHeight() - 5;
        return List.of(
            new Color(image.getRGB(5, 5)), new Color(image.getRGB(right, 5)),
            new Color(image.getRGB(5, bottom)), new Color(image.getRGB(right, bottom))
        );
    }

    private static BufferedImage createPage(Path file, int rotation) throws IOException {
        try (PDDocument document = new PDDocument()) {
            PDPage page = new PDPage(new PDRectangle(80, 120));
            page.setRotation(rotation);
            document.addPage(page);
            try (PDPageContentStream contents = new PDPageContentStream(document, page)) {
                contents.setNonStrokingColor(BLUE);
                contents.addRect(0, 0, 80, 120);
                contents.fill();
                contents.setNonStrokingColor(RED);
                contents.addRect(0, 60, 40, 60);
                contents.fill();
            }
            document.save(file.toFile());
            return new PDFRenderer(document).renderImage(0);
        }
    }
}
