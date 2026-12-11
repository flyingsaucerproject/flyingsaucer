package org.xhtmlrenderer.pdf.bug;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.pdfbox.text.TextPosition;
import org.junit.jupiter.api.Test;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.xhtmlrenderer.pdf.ITextRenderer;
import org.xhtmlrenderer.resource.XMLResource;

import java.io.IOException;
import java.io.Writer;
import java.net.URISyntaxException;
import java.nio.file.Path;

import static java.util.Objects.requireNonNull;
import static org.apache.pdfbox.pdmodel.graphics.state.RenderingMode.FILL_STROKE;
import static org.assertj.core.api.Assertions.assertThat;
import static org.openpdf.text.pdf.BaseFont.EMBEDDED;
import static org.openpdf.text.pdf.BaseFont.IDENTITY_H;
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
