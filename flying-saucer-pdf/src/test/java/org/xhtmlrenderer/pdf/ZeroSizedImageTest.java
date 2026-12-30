package org.xhtmlrenderer.pdf;

import org.apache.pdfbox.cos.COSName;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDResources;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import static org.apache.pdfbox.Loader.loadPDF;
import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Timeout.ThreadMode.SEPARATE_THREAD;

@Timeout(value = 30, threadMode = SEPARATE_THREAD) // an infinite loop cannot be interrupted
class ZeroSizedImageTest {
    private static final String PNG = "data:image/png;base64,iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mP8z8BQDwAEhQGAhKmMIQAAAABJRU5ErkJggg==";
    private static final String SVG = "<svg xmlns='http://www.w3.org/2000/svg' width='20' height='10' style='%s'><rect width='20' height='10' opacity='0.5'/></svg>";

    @ParameterizedTest
    @ValueSource(strings = {"width: 0; height: 0", "width: 0", "height: 0", "width: 0; height: 50px", "width: 50px; height: 0"})
    void zeroSizedImageIsNotPainted(String css) throws IOException {
        assertThat(paintedObjects("<img src='%s' style='%s'/>".formatted(PNG, css))).isEmpty();
        assertThat(paintedObjects(SVG.formatted(css))).isEmpty();
        assertThat(paintedObjects("<img data-barcode='code128' src='PR12345678' style='%s'/>".formatted(css))).isEmpty();
    }

    @Test
    void nonZeroImageIsPainted() throws IOException {
        assertThat(paintedObjects("<img src='%s' style='height: 50px'/>".formatted(PNG))).isNotEmpty();
        assertThat(paintedObjects(SVG.formatted("height: 50px"))).isNotEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"0 0", "0 auto", "auto 0", "0 10px", "10px 0"})
    void zeroSizedBackgroundIsNotPainted(String size) throws IOException {
        assertThat(paintedObjects("<div style='height: 50px; background-image: url(%s); background-size: %s'></div>".formatted(PNG, size))).isEmpty();
    }

    private static List<COSName> paintedObjects(String body) throws IOException {
        ITextRenderer renderer = ITextRenderer.fromString("<html><body>%s</body></html>".formatted(body));
        renderer.layout();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        renderer.createPDF(out);
        byte[] pdf = out.toByteArray();
        try (PDDocument document = loadPDF(pdf)) {
            PDResources resources = document.getPage(0).getResources();
            List<COSName> names = new ArrayList<>();
            resources.getXObjectNames().forEach(names::add);
            return names;
        }
    }
}
