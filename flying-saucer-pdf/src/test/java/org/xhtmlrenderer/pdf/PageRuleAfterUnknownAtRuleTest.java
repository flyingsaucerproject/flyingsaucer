package org.xhtmlrenderer.pdf;

import org.junit.jupiter.api.Test;
import org.openpdf.text.Rectangle;
import org.openpdf.text.pdf.PdfReader;

import java.io.ByteArrayOutputStream;
import java.io.IOException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

class PageRuleAfterUnknownAtRuleTest {
    @Test
    void pageSizeAfterKeyframes() throws IOException {
        byte[] pdf = render("""
            <html><head><style>
              @keyframes spin { from { opacity: 0; } to { opacity: 1; } }
              @page { size: A4 landscape; }
            </style></head><body>Report</body></html>
            """);

        try (PdfReader reader = new PdfReader(pdf)) {
            Rectangle page = reader.getPageSize(1);
            assertThat(page.getWidth()).isCloseTo(842, within(1f));
            assertThat(page.getHeight()).isCloseTo(595, within(1f));
        }
    }

    private static byte[] render(String html) {
        ITextRenderer renderer = new ITextRenderer();
        renderer.setDocumentFromString(html);
        renderer.layout();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        renderer.createPDF(out);
        return out.toByteArray();
    }
}
