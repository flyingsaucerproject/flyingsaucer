package org.xhtmlrenderer.swing;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.xhtmlrenderer.resource.ImageResource;

import java.awt.*;
import java.awt.image.BufferedImage;

import static java.awt.image.BufferedImage.TYPE_INT_ARGB;
import static org.assertj.core.api.Assertions.assertThat;
import static org.xhtmlrenderer.swing.ImageResourceLoader.NO_OP_REPAINT_LISTENER;

class DeferredImageReplacedElementTest {
    @ParameterizedTest
    @CsvSource({
        "-1, 50, 100, 50",
        "50, -1, 50, 25",
        "60, 70, 60, 70",
        "-1, -1, 200, 100",
        "0, 50, 0, 50",
        "0, 0, 0, 0",
        "-1, 0, 0, 0",
    })
    void scalesLoadedImageToRequestedSize(int width, int height, int expectedWidth, int expectedHeight) throws Exception {
        var image = new MutableFSImage(NO_OP_REPAINT_LISTENER);
        var resource = new ImageResource("https://example.com/image.png", image);
        var element = new DeferredImageReplacedElement(resource, NO_OP_REPAINT_LISTENER, width, height);
        assertThat(element.getIntrinsicWidth()).isEqualTo(width == -1 ? 1 : width);
        assertThat(element.getIntrinsicHeight()).isEqualTo(height == -1 ? 1 : height);

        EventQueue.invokeAndWait(() ->
            image.setImage(resource.getImageUri(), new BufferedImage(200, 100, TYPE_INT_ARGB), false));

        assertThat(element.getImage().getWidth(null)).isEqualTo(Math.max(1, expectedWidth));
        assertThat(element.getImage().getHeight(null)).isEqualTo(expectedWidth == 0 ? 1 : expectedHeight);
        assertThat(element.getIntrinsicWidth()).isEqualTo(expectedWidth);
        assertThat(element.getIntrinsicHeight()).isEqualTo(expectedHeight);
    }
}
