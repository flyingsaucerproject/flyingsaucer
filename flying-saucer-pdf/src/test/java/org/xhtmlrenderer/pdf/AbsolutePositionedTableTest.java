package org.xhtmlrenderer.pdf;

import com.codeborne.pdftest.PDF;
import org.junit.jupiter.api.Test;
import org.xhtmlrenderer.layout.Layer;
import org.xhtmlrenderer.newtable.TableBox;

import java.io.ByteArrayOutputStream;
import java.util.Optional;

import static com.codeborne.pdftest.assertj.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

/**
 * An absolutely positioned table with collapsed borders at the top of a page
 * used to fail with a NoSuchElementException during layout, because the table
 * had no block formatting context when it was moved below the page margin.
 */
class AbsolutePositionedTableTest {
    private static final String HTML = """
        <div>
          <table border="1" style="position: absolute; border-collapse: collapse;">
            <tr>
              <td>absolute table text</td>
            </tr>
          </table>
        </div>
        """;

    @Test
    void layoutOfAbsolutelyPositionedTableWithCollapsedBordersDoesNotThrow() {
        ITextRenderer renderer = new ITextRenderer();
        renderer.setDocumentFromString(HTML);

        assertThatCode(renderer::layout).doesNotThrowAnyException();
    }

    @Test
    void absolutelyPositionedTableIsPushedBelowThePageTop() {
        ITextRenderer renderer = new ITextRenderer();
        renderer.setDocumentFromString(HTML);
        renderer.layout();

        TableBox table = findTable(renderer.getRootBox().getLayer()).orElseThrow();
        assertThat(table).isNotNull();
        assertThat(table.getAbsY()).isGreaterThan(0);
    }

    @Test
    void absolutelyPositionedTableWithCollapsedBordersCanBeRenderedToPdf() {
        ITextRenderer renderer = new ITextRenderer();
        renderer.setDocumentFromString(HTML);
        renderer.layout();

        ByteArrayOutputStream out = new ByteArrayOutputStream();
        renderer.createPDF(out);

        assertThat(new PDF(out.toByteArray())).containsText("absolute table text");
    }

    private static Optional<TableBox> findTable(Layer layer) {
        if (layer.getMaster() instanceof TableBox table) {
            return Optional.of(table);
        }
        for (Layer child : layer.getChildren()) {
            Optional<TableBox> table = findTable(child);
            if (table.isPresent()) {
                return table;
            }
        }
        return Optional.empty();
    }
}
