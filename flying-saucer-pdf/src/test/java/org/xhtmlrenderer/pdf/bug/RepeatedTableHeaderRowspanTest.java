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
import java.util.IntSummaryStatistics;
import java.util.List;
import java.util.stream.IntStream;

import static java.lang.Math.abs;
import static java.lang.Math.max;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.withinPercentage;
import static org.xhtmlrenderer.pdf.TestUtils.printFile;

/**
 * Cells with a {@code rowspan} of a paginated table must keep their borders and background on every page:
 * the cells of the repeated {@code thead} and {@code tfoot}, and the body cells continued on the next page.
 */
class RepeatedTableHeaderRowspanTest {
    private static final Logger log = LoggerFactory.getLogger(RepeatedTableHeaderRowspanTest.class);
    private static final int DPI = 150;
    private static final int HEADER_BORDER = 0xC00000;
    private static final int HEADER_BACKGROUND = 0x00C000;
    private static final int FOOTER_BORDER = 0x0000C0;
    private static final int FOOTER_BACKGROUND = 0xC0C000;
    private static final int SPANNING_CELL_BACKGROUND = 0x00C0C0;
    /**
     * Rows are about 37 pixels high, horizontal borders 3 pixels: a longer run of border colour is a vertical border.
     */
    private static final int MIN_VERTICAL_BORDER_PIXELS = 20;
    /**
     * Rasterization may shift an edge of the same border by a pixel from page to page.
     */
    private static final int TOLERANCE_PIXELS = 1;

    private static final String HEADER = """
        <thead>
          <tr><td colspan="4">Book of Plots</td></tr>
          <tr><td rowspan="2">Plot</td><td colspan="2">Category 1</td><td rowspan="2">Category 2</td></tr>
          <tr><td>Owners</td><td>Tenants</td></tr>
        </thead>
        """;
    private static final String FOOTER = """
        <tfoot>
          <tr><td rowspan="2">Total</td><td colspan="2">Category 1</td><td rowspan="2">Category 2</td></tr>
          <tr><td>Owners</td><td>Tenants</td></tr>
        </tfoot>
        """;
    private static final String ROW = "<tr><td>Plot</td><td>Owner</td><td>Tenant</td><td>Other</td></tr>";

    @ParameterizedTest
    @ValueSource(strings = {"collapse", "separate"})
    void repeatedHeaderIsPaintedLikeOnTheFirstPage(String borderCollapse) throws IOException {
        assertRepeatedSection(html(borderCollapse, HEADER, ROW.repeat(60)), "thead", HEADER_BORDER, HEADER_BACKGROUND);
    }

    @ParameterizedTest
    @ValueSource(strings = {"collapse", "separate"})
    void repeatedFooterIsPaintedLikeOnTheFirstPage(String borderCollapse) throws IOException {
        assertRepeatedSection(html(borderCollapse, FOOTER, ROW.repeat(60)), "tfoot", FOOTER_BORDER, FOOTER_BACKGROUND);
    }

    @ParameterizedTest
    @ValueSource(strings = {"collapse", "separate"})
    void bodyCellContinuedOnNextPageStartsBelowRepeatedHeader(String borderCollapse) throws IOException {
        String body = ROW.repeat(5)
            + "<tr><td rowspan=\"40\" class=\"spanning\">Spanning</td><td>Owner</td><td>Tenant</td><td>Other</td></tr>"
            + "<tr><td>Owner</td><td>Tenant</td><td>Other</td></tr>".repeat(39)
            + ROW.repeat(15);
        byte[] pdf = createPdf(html(borderCollapse, HEADER, body), "repeated-thead-rowspan-body-" + borderCollapse + ".pdf");

        try (PDDocument document = Loader.loadPDF(pdf)) {
            assertThat(document.getNumberOfPages()).isGreaterThan(2);
            PDFRenderer renderer = new PDFRenderer(document);
            SectionPixels firstPageHeader = sectionPixels(renderer.renderImageWithDPI(0, DPI), HEADER_BORDER, HEADER_BACKGROUND);

            BufferedImage secondPage = renderer.renderImageWithDPI(1, DPI);
            assertSameSection(sectionPixels(secondPage, HEADER_BORDER, HEADER_BACKGROUND), firstPageHeader, "thead", 2);

            IntSummaryStatistics header = rowsWithColor(secondPage, HEADER_BACKGROUND);
            IntSummaryStatistics spanningCell = rowsWithColor(secondPage, SPANNING_CELL_BACKGROUND);
            assertThat(spanningCell.getCount())
                .as("rows with the background of the continued spanning cell on page 2")
                .isPositive();
            assertThat(spanningCell.getMin())
                .as("top of the continued spanning cell on page 2")
                .isGreaterThan(header.getMax());
        }
    }

    private void assertRepeatedSection(String html, String section, int borderColor, int backgroundColor) throws IOException {
        byte[] pdf = createPdf(html, "repeated-" + section + "-rowspan.pdf");

        try (PDDocument document = Loader.loadPDF(pdf)) {
            assertThat(document.getNumberOfPages()).isGreaterThan(2);
            PDFRenderer renderer = new PDFRenderer(document);

            SectionPixels firstPage = sectionPixels(renderer.renderImageWithDPI(0, DPI), borderColor, backgroundColor);
            // at least the 4 vertical borders around "Plot | Category 1 | Category 2", 3 pixels wide each
            assertThat(firstPage.verticalBorderColumns()).hasSizeGreaterThanOrEqualTo(4 * 3);
            assertThat(firstPage.background()).isPositive();

            for (int page = 1; page < document.getNumberOfPages(); page++) {
                SectionPixels repeated = sectionPixels(renderer.renderImageWithDPI(page, DPI), borderColor, backgroundColor);
                assertSameSection(repeated, firstPage, section, page + 1);
            }
        }
    }

    private static void assertSameSection(SectionPixels actual, SectionPixels expected, String section, int pageNumber) {
        assertThat(actual.verticalBorderColumns())
            .as("vertical borders of the repeated %s on page %s", section, pageNumber)
            .allMatch(x -> isNear(x, expected.verticalBorderColumns()));
        assertThat(expected.verticalBorderColumns())
            .as("vertical borders of the %s on page 1, missing on page %s", section, pageNumber)
            .allMatch(x -> isNear(x, actual.verticalBorderColumns()));
        assertThat(actual.background())
            .as("background of the repeated %s on page %s", section, pageNumber)
            .isCloseTo(expected.background(), withinPercentage(1));
    }

    private static boolean isNear(int x, List<Integer> columns) {
        return columns.stream().anyMatch(column -> abs(column - x) <= TOLERANCE_PIXELS);
    }

    private static byte[] createPdf(String html, String fileName) throws IOException {
        byte[] pdf = new ITextRenderer().createPDF(XMLResource.load(html).getDocument());
        printFile(log, pdf, fileName);
        return pdf;
    }

    private record SectionPixels(List<Integer> verticalBorderColumns, long background) {
    }

    private static SectionPixels sectionPixels(BufferedImage image, int borderColor, int backgroundColor) {
        List<Integer> verticalBorderColumns = IntStream.range(0, image.getWidth())
            .filter(x -> longestRun(image, x, borderColor) >= MIN_VERTICAL_BORDER_PIXELS)
            .boxed()
            .toList();
        long background = IntStream.range(0, image.getHeight())
            .mapToLong(y -> IntStream.range(0, image.getWidth()).filter(x -> rgb(image, x, y) == backgroundColor).count())
            .sum();
        return new SectionPixels(verticalBorderColumns, background);
    }

    private static IntSummaryStatistics rowsWithColor(BufferedImage image, int color) {
        return IntStream.range(0, image.getHeight())
            .filter(y -> IntStream.range(0, image.getWidth()).anyMatch(x -> rgb(image, x, y) == color))
            .summaryStatistics();
    }

    private static int longestRun(BufferedImage image, int x, int color) {
        int longest = 0;
        int current = 0;
        for (int y = 0; y < image.getHeight(); y++) {
            current = rgb(image, x, y) == color ? current + 1 : 0;
            longest = max(longest, current);
        }
        return longest;
    }

    private static int rgb(BufferedImage image, int x, int y) {
        return image.getRGB(x, y) & 0xFFFFFF;
    }

    private static String html(String borderCollapse, String headerOrFooter, String body) {
        return """
            <html>
              <head>
                <style>
                  @page { size: A5 landscape; margin: 10mm; }
                  body { margin: 0; }
                  table { width: 100%%; border-collapse: %s; -fs-table-paginate: paginate; }
                  td { border: 2px solid black; padding: 2px; }
                  thead td { border-color: #c00000; background: #00c000; }
                  tfoot td { border-color: #0000c0; background: #c0c000; }
                  td.spanning { background: #00c0c0; }
                </style>
              </head>
              <body>
                <table>
                  %s
                  <tbody>
                    %s
                  </tbody>
                </table>
              </body>
            </html>
            """.formatted(borderCollapse, headerOrFooter, body);
    }
}
