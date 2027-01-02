package org.xhtmlrenderer.css.parser.property;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.xhtmlrenderer.css.parser.CSSParser;
import org.xhtmlrenderer.css.sheet.PropertyDeclaration;
import org.xhtmlrenderer.css.sheet.Ruleset;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.xhtmlrenderer.css.sheet.StylesheetInfo.Origin.AUTHOR;

class BackgroundLayersParsingTest {
    private final List<String> errors = new ArrayList<>();
    private final CSSParser parser = new CSSParser((uri, message) -> errors.add(message));

    @ParameterizedTest
    @ValueSource(strings = {
        "background-image: url(a.png), none, linear-gradient(to right, red, blue)",
        "background-repeat: repeat-x, no-repeat",
        "background-attachment: scroll, fixed",
        "background-position: top left, 10px, 50% 1em",
        "background-size: cover, auto, 10px 50%",
        "background-blend-mode: normal, multiply",
    })
    void listOfLayers(String css) {
        assertThat(parse(css)).hasSize(1);
        assertThat(errors).isEmpty();
    }

    @Test
    void shorthandWithLayers() {
        assertThat(parse("background: url(a.png) no-repeat, url(b.png) fixed 10px 20px red"))
            .extracting(declaration -> declaration.getCSSName() + ": " + declaration.getValue().getCssText())
            .containsExactly(
                "background-color: #ff0000",
                "background-image: [[url(a.png)], [url(b.png)]]",
                "background-repeat: [[no-repeat], [repeat]]",
                "background-attachment: [[scroll], [fixed]]",
                "background-position: [[0%, 0%], [10px, 20px]]"
            );
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "background-image: url(a.png), red",
        "background-image: url(a.png) url(b.png)",
        "background-image: url(a.png), inherit",
        "background-repeat: no-repeat, left",
        "background-size: cover, -1px 10px",
        "background-size: auto, -1px",
        "background-size: -1px",
        "background-blend-mode: multiply, unknown",
        "background: red url(a.png), url(b.png)",
        "background: #ff0000 url(a.png), url(b.png)",
        "background: transparent url(a.png), url(b.png)",
    })
    void declarationWithInvalidLayerIsIgnored(String css) {
        assertThat(parse(css)).isEmpty();
        assertThat(errors).hasSize(1);
    }

    private List<PropertyDeclaration> parse(String css) {
        Ruleset ruleset = parser.parseDeclaration(AUTHOR, css);
        return ruleset.getPropertyDeclarations();
    }
}
