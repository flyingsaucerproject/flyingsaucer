package org.xhtmlrenderer.pdf.bug;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.pdfbox.text.TextPosition;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.xhtmlrenderer.pdf.ITextRenderer;
import org.xhtmlrenderer.resource.XMLResource;

import java.io.IOException;
import java.io.Writer;
import java.net.URISyntaxException;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;

import static java.util.Objects.requireNonNull;
import static org.apache.pdfbox.pdmodel.graphics.state.RenderingMode.FILL_STROKE;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;
import static org.openpdf.text.pdf.BaseFont.EMBEDDED;
import static org.openpdf.text.pdf.BaseFont.IDENTITY_H;
import static org.openpdf.text.pdf.BaseFont.TIMES_BOLD;
import static org.openpdf.text.pdf.BaseFont.TIMES_ROMAN;
import static org.xhtmlrenderer.pdf.TestUtils.pageContent;
import static org.xhtmlrenderer.pdf.TestUtils.printFile;

/**
 * List markers are painted before the text of their page. They must be drawn with
 * the font weight and style of their own list item, not with the weight and style of
 * the last text painted on the previous page.
 */
class ListMarkerFontWeightTest {
    private static final Logger log = LoggerFactory.getLogger(ListMarkerFontWeightTest.class);
    private static final String FILL_STROKE_RENDERING_MODE = "2 Tr";
    private static final String ITALIC_SHEAR = "0.21256";
    private static final String LIST = "<ol><li>A</li><li>B</li></ol>";

    @Test
    void listMarkersAfterBoldTextOnPreviousPageAreNotEmulatedBold() throws IOException {
        byte[] pdf = renderListOnSecondPage("<p><b>Bold text</b></p>");
        printFile(log, pdf, "list-marker-after-bold-text.pdf");

        assertThat(pageContent(pdf, 2))
                .contains("(1.")
                .doesNotContain(FILL_STROKE_RENDERING_MODE);
    }

    @Test
    void listMarkersAfterItalicTextOnPreviousPageAreNotEmulatedItalic() throws IOException {
        byte[] pdf = renderListOnSecondPage("<p><i>Italic text</i></p>");
        printFile(log, pdf, "list-marker-after-italic-text.pdf");

        assertThat(pageContent(pdf, 2))
                .contains("(1.")
                .doesNotContain(ITALIC_SHEAR);
    }

    /**
     * Jacquard 24 has no bold face, so bold text in it is emulated by stroking the glyphs.
     * The markers of a bold list must be emulated too, like the text of its items.
     */
    @Test
    void listMarkersOfBoldListInFontWithoutBoldFaceAreEmulatedBold() throws IOException, URISyntaxException {
        String page = """
            <html>
              <head>
                <style>
                  @page { size: A6; margin: 1cm; }
                  body { font-family: 'Jacquard 24'; font-size: 12pt; }
                  ol { font-weight: bold; }
                </style>
              </head>
              <body>
                <ol>
                  <li>First item</li>
                  <li>Second item</li>
                  <li>Third item</li>
                </ol>
              </body>
            </html>
            """;
        ITextRenderer renderer = new ITextRenderer();
        renderer.getFontResolver().addFont(resourcePath("/fonts/Jacquard24-Regular.ttf"), IDENTITY_H, EMBEDDED);
        byte[] pdf = renderer.createPDF(XMLResource.load(page).getDocument());
        printFile(log, pdf, "bold-list-marker-in-font-without-bold-face.pdf");

        assertThat(emulatedBoldText(pdf)).contains("1.", "2.", "3.");
    }

    @Test
    void markerFontIsUsedForBothMeasuringAndDrawingTheNumber() throws IOException {
        Map<String, TextPosition> glyphs = renderGlyphs(
                "ol li:first-child::marker { font-weight: bold; font-size: 2em; }", LIST);

        assertThat(glyphs).containsKeys("1", "2", "A", "B");
        TextPosition first = glyphs.get("1");
        TextPosition second = glyphs.get("2");
        assertThat(first.getFont().getName()).isEqualTo(TIMES_BOLD);
        assertThat(second.getFont().getName()).isEqualTo(TIMES_ROMAN);
        assertThat(glyphs.get("A").getFont().getName()).isEqualTo(TIMES_ROMAN);
        assertThat(first.getFontSize()).isGreaterThan(second.getFontSize());
        // Both items start at the same position, so the wider marker starts further left.
        assertThat(first.getXDirAdj()).isLessThan(second.getXDirAdj());
        assertThat(glyphs.get("A").getXDirAdj()).isEqualTo(glyphs.get("B").getXDirAdj());
    }

    @Test
    void zeroSizeMarkerIsNotDrawn() throws IOException {
        Map<String, TextPosition> glyphs = renderGlyphs("li:first-child::marker { font-size: 0; }", LIST);

        assertThat(glyphs).containsKeys("A", "B", "2").doesNotContainKey("1");
    }

    @ParameterizedTest
    @ValueSource(strings = {"inside", "outside"})
    void consecutiveLargeMarkersDoNotOverlap(String position) throws IOException {
        Map<String, TextPosition> glyphs = renderGlyphs("""
                li { font-size: 12px; list-style-position: %s; }
                li::marker { font-size: 3em; }
                """.formatted(position), LIST);

        TextPosition first = glyphs.get("1");
        TextPosition second = glyphs.get("2");
        assertThat(first.getFontSize()).isGreaterThan(glyphs.get("A").getFontSize());
        assertThat(second.getYDirAdj() - first.getYDirAdj()).isGreaterThanOrEqualTo(second.getHeightDir());
    }

    @ParameterizedTest
    @ValueSource(strings = {"inside", "outside"})
    void ordinaryMarkerKeepsTheParagraphLineHeight(String position) throws IOException {
        Map<String, TextPosition> glyphs = renderGlyphs("""
                ol, p { margin: 0; padding: 0; }
                li { list-style-position: %s; font-size: 16px; line-height: 20px; }
                li p { font-size: 12px; line-height: 14px; }
                """.formatted(position), "<ol><li><p>A</p></li><li><p>B</p></li></ol>");

        // 14 CSS pixels at 96 dpi.
        assertThat(glyphs.get("B").getYDirAdj() - glyphs.get("A").getYDirAdj()).isCloseTo(10.5f, within(0.01f));
    }

    @Test
    void markerInheritsTheComputedFontSizeOfTheListItem() throws IOException {
        Map<String, TextPosition> glyphs = renderGlyphs("""
                ol { font: medium serif; }
                li { font-size: larger; }
                li:first-child::marker { font-weight: bold; }
                """, LIST);

        assertThat(glyphs.get("1").getFont().getName()).isEqualTo(TIMES_BOLD);
        assertThat(glyphs.get("1").getFontSize()).isEqualTo(glyphs.get("2").getFontSize());
        assertThat(glyphs.get("A").getFontSize()).isEqualTo(glyphs.get("B").getFontSize());
    }

    @Test
    void hoverDoesNotStyleMarkersInAPdf() throws IOException {
        Map<String, TextPosition> glyphs = renderGlyphs("li:hover::marker { font-weight: bold; }", LIST);

        assertThat(glyphs.get("1").getFont().getName()).isEqualTo(TIMES_ROMAN);
        assertThat(glyphs.get("2").getFont().getName()).isEqualTo(TIMES_ROMAN);
    }

    @Test
    void markerInsideHasDoesNotMatchAnOrdinaryElement() throws IOException {
        Map<String, TextPosition> glyphs = renderGlyphs("""
                p:has(> span::marker) { display: none; }
                p:has(> b) { display: none; }
                """, "<p><span>A</span></p><p><b>B</b></p><p>C</p>");

        assertThat(glyphs).containsKeys("A", "C").doesNotContainKey("B");
    }

    @ParameterizedTest
    @CsvSource({"400, bolder, Times-Bold", "900, lighter, Times-Bold", "300, bolder, Times-Roman"})
    void markerWeightIsRelativeToTheListItem(int parent, String relative, String expected) throws IOException {
        Map<String, TextPosition> glyphs = renderGlyphs("""
                li { font-weight: %d; }
                li::marker { font-weight: %s; }
                """.formatted(parent, relative), LIST);

        assertThat(glyphs.get("1").getFont().getName()).isEqualTo(expected);
    }

    @Test
    void markerWeightIsEmulatedOnlyForTheNumbers() throws IOException, URISyntaxException {
        String page = """
            <html><head><style>
              body { font-family: 'Jacquard 24'; }
              ol li::marker { font-weight: bold; }
            </style></head>
            <body><ol><li>A</li><li>B</li></ol></body></html>
            """;
        ITextRenderer renderer = new ITextRenderer();
        renderer.getFontResolver().addFont(resourcePath("/fonts/Jacquard24-Regular.ttf"), IDENTITY_H, EMBEDDED);
        byte[] pdf = renderer.createPDF(XMLResource.load(page).getDocument());

        assertThat(emulatedBoldText(pdf)).contains("1.", "2.").doesNotContain("A", "B");
    }

    @ParameterizedTest
    @CsvSource({"400, bolder, bolder, Times-Bold", "900, lighter, lighter, Times-Roman",
            "900, lighter, inherit, Times-Bold", "lighter, inherit, bolder, Times-Roman"})
    void markerWeightUsesTheComputedItemWeight(String parent, String item, String marker, String expected) throws IOException {
        Map<String, TextPosition> glyphs = renderGlyphs("""
                ol { font-weight: %s; }
                li { font-weight: %s; }
                li::marker { font-weight: %s; }
                """.formatted(parent, item, marker), LIST);

        assertThat(glyphs.get("1").getFont().getName()).isEqualTo(expected);
    }

    private static Map<String, TextPosition> renderGlyphs(String css, String body) throws IOException {
        String page = """
            <html><head><style>body { font-family: serif; } %s</style></head>
            <body>%s</body></html>
            """.formatted(css, body);
        byte[] pdf = new ITextRenderer().createPDF(XMLResource.load(page).getDocument());
        Map<String, TextPosition> glyphs = new HashMap<>();
        try (PDDocument document = Loader.loadPDF(pdf)) {
            new PDFTextStripper() {
                @Override
                protected void processTextPosition(TextPosition position) {
                    glyphs.put(position.getUnicode(), position);
                }
            }.writeText(document, Writer.nullWriter());
        }
        return glyphs;
    }

    private static byte[] renderListOnSecondPage(String lastTextOnFirstPage) {
        String page = """
            <html>
              <head>
                <style>
                  @page { size: A6; margin: 1cm; }
                  body { font-family: serif; font-size: 12pt; }
                </style>
              </head>
              <body>
                %s
                <ol style="page-break-before: always">
                  <li>First item</li>
                  <li>Second item</li>
                  <li>Third item</li>
                </ol>
              </body>
            </html>
            """.formatted(lastTextOnFirstPage);

        return new ITextRenderer().createPDF(XMLResource.load(page).getDocument());
    }

    private static String emulatedBoldText(byte[] pdf) throws IOException {
        try (PDDocument document = Loader.loadPDF(pdf)) {
            FillStrokeTextStripper stripper = new FillStrokeTextStripper();
            stripper.writeText(document, Writer.nullWriter());
            return stripper.text.toString();
        }
    }

    private static final class FillStrokeTextStripper extends PDFTextStripper {
        private final StringBuilder text = new StringBuilder();

        @Override
        protected void processTextPosition(TextPosition position) {
            if (getGraphicsState().getTextState().getRenderingMode() == FILL_STROKE) {
                text.append(position.getUnicode());
            }
        }
    }

    private String resourcePath(String name) throws URISyntaxException {
        return Path.of(requireNonNull(getClass().getResource(name)).toURI()).toString();
    }
}
