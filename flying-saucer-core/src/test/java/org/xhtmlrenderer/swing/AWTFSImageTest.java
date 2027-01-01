package org.xhtmlrenderer.swing;

import org.junit.jupiter.api.Test;

import java.awt.image.BufferedImage;

import static java.awt.image.BufferedImage.TYPE_INT_RGB;
import static org.assertj.core.api.Assertions.assertThat;

class AWTFSImageTest {
    private final AWTFSImage image = new AWTFSImage.NewAWTFSImage(new BufferedImage(200, 100, TYPE_INT_RGB));

    @Test
    void scalesOnlyOnceToTheSameSize() {
        AWTFSImage scaled = scale(100, 50);

        assertThat(scaled.getWidth()).isEqualTo(100);
        assertThat(scaled.getHeight()).isEqualTo(50);
        assertThat(scale(100, 50)).isSameAs(scaled);
        assertThat(scale(100, -1)).isSameAs(scaled);
        assertThat(scale(-1, 50)).isSameAs(scaled);
    }

    @Test
    void differentSizesAreIndependent() {
        AWTFSImage small = scale(20, 10);
        AWTFSImage big = scale(400, 200);

        assertThat(big.getWidth()).isEqualTo(400);
        assertThat(scale(20, 10)).isSameAs(small);
        assertThat(scale(400, 200)).isSameAs(big);
        assertThat(image.getWidth()).isEqualTo(200);
    }

    @Test
    void remembersOnlyFewRecentlyUsedSizes() {
        AWTFSImage first = scale(10, 10);
        AWTFSImage second = scale(20, 10);
        assertThat(scale(30, 10)).isNotNull();
        assertThat(scale(40, 10)).isNotNull();
        assertThat(scale(10, 10)).isSameAs(first);

        assertThat(scale(50, 10)).isNotNull();

        assertThat(scale(10, 10)).isSameAs(first);
        assertThat(scale(20, 10)).isNotSameAs(second);
    }

    private AWTFSImage scale(int width, int height) {
        return image.scale(width, height);
    }
}
