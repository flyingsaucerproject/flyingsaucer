package org.xhtmlrenderer.pdf;

import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

/**
 * An absolutely positioned table with collapsed borders at the top of a page
 * used to fail with a NoSuchElementException during layout, because the table
 * had no block formatting context when it was moved below the page margin.
 */
class AbsolutePositionedTableTest {
    private static final String HTML = """
        <html>
          <body>
            <div>
              <table border="1" style="position: absolute; border-collapse: collapse;">
                <tr>
                  <td />
                </tr>
              </table>
            </div>
          </body>
        </html>
        """;

    @Test
    void layoutOfAbsolutelyPositionedTableWithCollapsedBordersDoesNotThrow() {
        ITextRenderer renderer = new ITextRenderer();
        renderer.setDocumentFromString(HTML);

        assertThatCode(renderer::layout).doesNotThrowAnyException();
    }

    @Test
    void absolutelyPositionedTableWithCollapsedBordersCanBeRenderedToPdf() {
        ITextRenderer renderer = new ITextRenderer();
        renderer.setDocumentFromString(HTML);
        renderer.layout();

        ByteArrayOutputStream out = new ByteArrayOutputStream();
        renderer.createPDF(out);

        assertThat(out.toByteArray()).isNotEmpty();
    }
}
