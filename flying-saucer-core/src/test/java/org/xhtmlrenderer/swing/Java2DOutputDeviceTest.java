package org.xhtmlrenderer.swing;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.xhtmlrenderer.simple.Graphics2DRenderer;

import java.awt.Color;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;

public class Java2DOutputDeviceTest {
    @Test
    public void renderedLinearGradientPreservesAlpha(@TempDir Path tempDir) throws Exception {
        Path htmlFile = tempDir.resolve("alpha-gradient.xhtml");
        Files.writeString(htmlFile, """
                <html xmlns="http://www.w3.org/1999/xhtml">
                  <head><style>
                    html, body, div { margin: 0; padding: 0; }
                    div { width: 20px; height: 20px;
                          background-image: linear-gradient(to right,
                              rgba(12, 34, 56, 0.25), rgba(12, 34, 56, 0.25)); }
                  </style></head>
                  <body><div></div></body>
                </html>
                """);

        BufferedImage rendered = Graphics2DRenderer.renderToImage(htmlFile.toUri().toString(), 20, 20);

        Color pixel = new Color(rendered.getRGB(5, 5), true);
        // Graphics2DRenderer paints onto an opaque white panel. These values are the
        // 25%-opaque gradient color composited over white; ignoring the stop alpha
        // would leave the uncomposited (12, 34, 56) color instead.
        assertEquals(194, pixel.getRed());
        assertEquals(200, pixel.getGreen());
        assertEquals(205, pixel.getBlue());
        assertEquals(255, pixel.getAlpha());
    }
}
