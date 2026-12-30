package org.xhtmlrenderer.swing;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import javax.imageio.ImageIO;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static java.awt.image.BufferedImage.TYPE_INT_RGB;
import static java.util.Arrays.stream;
import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Timeout.ThreadMode.SEPARATE_THREAD;
import static org.xhtmlrenderer.util.ImageUtil.withGraphics;

@Timeout(value = 30, threadMode = SEPARATE_THREAD) // an infinite loop cannot be interrupted
class ZeroSizedImageTest {
    @TempDir
    private Path dir;

    @BeforeEach
    void createImages() throws IOException {
        createRedImage("image.png", 200, 100);
        createRedImage("line.png", 1000, 1);
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "width: 0; height: 0", "width: 0", "height: 0", "width: 0; height: 50px", "width: 50px; height: 0",
    })
    void zeroSizedImageIsNotPainted(String css) throws IOException {
        assertThat(redPixels("<img src='image.png' style='%s'/>".formatted(css))).isZero();
    }

    @Test
    void nonZeroImageIsPainted() throws IOException {
        assertThat(redPixels("<img src='image.png' style='height: 50px'/>")).isEqualTo(100 * 50);
    }

    @ParameterizedTest
    @ValueSource(strings = {"width: 100px", "-fs-fit-images-to-width: 100px"})
    void thinImageDoesNotDisappearWhenScaledDown(String css) throws IOException {
        assertThat(redPixels("<img src='line.png' style='%s'/>".formatted(css))).isEqualTo(100);
    }

    @ParameterizedTest
    @ValueSource(strings = {"0 0", "0 auto", "auto 0", "0 10px", "10px 0"})
    void zeroSizedBackgroundIsNotPainted(String size) throws IOException {
        assertThat(redPixels("<div style='height: 50px; background-image: url(image.png); background-size: %s'></div>".formatted(size))).isZero();
    }

    private void createRedImage(String name, int width, int height) throws IOException {
        BufferedImage image = new BufferedImage(width, height, TYPE_INT_RGB);
        withGraphics(image, g -> {
            g.setColor(Color.RED);
            g.fillRect(0, 0, width, height);
        });
        ImageIO.write(image, "png", dir.resolve(name).toFile());
    }

    private long redPixels(String body) throws IOException {
        Path html = dir.resolve("page.html");
        Files.writeString(html, "<html><body style='margin: 0'>%s</body></html>".formatted(body));
        BufferedImage page = new Java2DRenderer(html.toFile(), 400, 300).getImage();
        int[] pixels = page.getRGB(0, 0, page.getWidth(), page.getHeight(), null, 0, page.getWidth());
        return stream(pixels).filter(rgb -> rgb == Color.RED.getRGB()).count();
    }
}
