package org.xhtmlrenderer.extend;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.assertj.core.api.Assertions.assertThat;

class SizeTest {
    @ParameterizedTest
    @CsvSource({
        "200, 100, -1, -1, 200, 100",
        "200, 100, 60, 70, 60, 70",
        "200, 100, 50, -1, 50, 25",
        "200, 100, -1, 50, 100, 50",
        "200, 100, 0, 0, 0, 0",
        "200, 100, 0, -1, 0, 0",
        "200, 100, -1, 0, 0, 0",
        "200, 100, 0, 50, 0, 50",
        "1000, 1, 50, -1, 50, 1",
        "1, 1000, -1, 50, 1, 50",
        "0, 0, 50, -1, 50, 0",
    })
    void scale(int width, int height, int targetWidth, int targetHeight, int expectedWidth, int expectedHeight) {
        assertThat(new Size(width, height).scale(targetWidth, targetHeight))
            .isEqualTo(new Size(expectedWidth, expectedHeight));
    }
}
