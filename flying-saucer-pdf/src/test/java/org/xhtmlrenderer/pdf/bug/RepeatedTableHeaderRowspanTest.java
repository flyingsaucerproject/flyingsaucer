package org.xhtmlrenderer.pdf.bug;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.rendering.PDFRenderer;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.xhtmlrenderer.pdf.ITextRenderer;
import org.xhtmlrenderer.resource.XMLResource;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.util.List;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.withinPercentage;
import static org.xhtmlrenderer.pdf.TestUtils.printFile;

/**
 * A cell with a {@code rowspan} in the {@code thead} of a paginated table must keep its borders and
 * background when the header is repeated on the following pages, not only on the first page.
 */
class RepeatedTableHeaderRowspanTest {
    private static final Logger log = LoggerFactory.getLogger(RepeatedTableHeaderRowspanTest.class);
    private static final int DPI = 150;
    private static final int HEADER_BORDER = 0xC00000;
    private static final int HEADER_BACKGROUND = 0x00C000;
    /**
     * Header rows are about 37 pixels high, horizontal borders 3 pixels: a longer run of border colour is a vertical border.
     */
    private static final int MIN_VERTICAL_BORDER_PIXELS = 20;

    @ParameterizedTest
    @ValueSource(strings = {"collapse", "separate"})
    void repeatedHeaderIsPaintedLikeOnTheFirstPage(String borderCollapse) throws IOException {
        byte[] pdf = new ITextRenderer().createPDF(XMLResource.load(html(borderCollapse)).getDocument());
        printFile(log, pdf, "repeated-thead-rowspan-" + borderCollapse + ".pdf");

        try (PDDocument document = Loader.loadPDF(pdf)) {
            assertThat(document.getNumberOfPages()).isGreaterThan(2);
            PDFRenderer renderer = new PDFRenderer(document);

            HeaderPixels firstPage = headerPixels(renderer.renderImageWithDPI(0, DPI));
            // at least the 4 vertical borders around "Plot | Category 1 | Category 2", 3 pixels wide each
            assertThat(firstPage.verticalBorderColumns()).hasSizeGreaterThanOrEqualTo(4 * 3);
            assertThat(firstPage.background()).isPositive();

            for (int page = 1; page < document.getNumberOfPages(); page++) {
                HeaderPixels repeated = headerPixels(renderer.renderImageWithDPI(page, DPI));
                assertThat(repeated.verticalBorderColumns())
                    .as("vertical borders of the repeated header on page %s", page + 1)
                    .isEqualTo(firstPage.verticalBorderColumns());
                assertThat(repeated.background())
                    .as("background of the repeated header on page %s", page + 1)
                    .isCloseTo(firstPage.background(), withinPercentage(1));
            }
        }
    }

    private record HeaderPixels(List<Integer> verticalBorderColumns, long background) {
    }

    private static HeaderPixels headerPixels(BufferedImage image) {
        List<Integer> verticalBorderColumns = IntStream.range(0, image.getWidth())
            .filter(x -> longestBorderRun(image, x) >= MIN_VERTICAL_BORDER_PIXELS)
            .boxed()
            .toList();
        long background = IntStream.range(0, image.getHeight())
            .mapToLong(y -> IntStream.range(0, image.getWidth()).filter(x -> rgb(image, x, y) == HEADER_BACKGROUND).count())
            .sum();
        return new HeaderPixels(verticalBorderColumns, background);
    }

    private static int longestBorderRun(BufferedImage image, int x) {
        int longest = 0;
        int current = 0;
        for (int y = 0; y < image.getHeight(); y++) {
            current = rgb(image, x, y) == HEADER_BORDER ? current + 1 : 0;
            longest = Math.max(longest, current);
        }
        return longest;
    }

    private static int rgb(BufferedImage image, int x, int y) {
        return image.getRGB(x, y) & 0xFFFFFF;
    }

    private static String html(String borderCollapse) {
        return """
            <html>
              <head>
                <style>
                  @page { size: A5 landscape; margin: 10mm; }
                  body { margin: 0; }
                  table { width: 100%%; border-collapse: %s; -fs-table-paginate: paginate; }
                  td { border: 2px solid black; padding: 2px; }
                  thead td { border-color: #c00000; background: #00c000; }
                </style>
              </head>
              <body>
                <table>
                  <thead>
                    <tr><td colspan="4">Book of Plots</td></tr>
                    <tr><td rowspan="2">Plot</td><td colspan="2">Category 1</td><td rowspan="2">Category 2</td></tr>
                    <tr><td>Owners</td><td>Tenants</td></tr>
                  </thead>
                  <tbody>
                    %s
                  </tbody>
                </table>
              </body>
            </html>
            """.formatted(borderCollapse, "<tr><td>Plot</td><td>Owner</td><td>Tenant</td><td>Other</td></tr>".repeat(60));
    }
}
