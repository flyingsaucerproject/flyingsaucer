package org.xhtmlrenderer.css.parser.property;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.xhtmlrenderer.css.constants.CSSName;
import org.xhtmlrenderer.css.parser.CSSParser;
import org.xhtmlrenderer.css.parser.FSRGBColor;
import org.xhtmlrenderer.css.parser.PropertyValue;
import org.xhtmlrenderer.css.sheet.PropertyDeclaration;
import org.xhtmlrenderer.css.sheet.Ruleset;
import org.xhtmlrenderer.css.sheet.Stylesheet;

import java.io.IOException;
import java.io.StringReader;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.xhtmlrenderer.css.constants.CSSName.BACKGROUND_COLOR;
import static org.xhtmlrenderer.css.constants.CSSName.BORDER_TOP_COLOR;
import static org.xhtmlrenderer.css.constants.CSSName.COLOR;
import static org.xhtmlrenderer.css.sheet.StylesheetInfo.Origin.AUTHOR;

class ConversionsTest {

    @Test
    void violetMatchesW3cHexValue() {
        assertThat(Conversions.getColor("violet")).isEqualTo(new FSRGBColor(0xEE82EE));
    }

    @ParameterizedTest
    @CsvSource({
        "bisque, #ffe4c4",
        "blanchedalmond, #ffebcd",
        "darkgrey, #a9a9a9",
        "darkslategrey, #2f4f4f",
        "dimgrey, #696969",
        "lightgray, #d3d3d3",
        "lightslategrey, #778899",
        "rebeccapurple, #663399",
        "slategrey, #708090",
        "violet, #ee82ee"
    })
    void supportsW3cNamedColors(String name, String expectedHex) {
        FSRGBColor color = Conversions.getColor(name);
        assertThat(color).isNotNull().hasToString(expectedHex);
    }

    @Test
    void colorLookupIsCaseInsensitive() {
        assertThat(Conversions.getColor("Violet")).isEqualTo(new FSRGBColor(0xEE82EE));
        assertThat(Conversions.getColor("RebeccaPurple")).isEqualTo(new FSRGBColor(0x663399));
        assertThat(Conversions.getColor("LightGray")).isEqualTo(new FSRGBColor(0xD3D3D3));
        assertThat(Conversions.getColor("UNKNOWN_COLOR")).isNull();
    }

    @Test
    void parsesNamedColorsInStylesheet() throws IOException {
        List<String> errors = new ArrayList<>();
        CSSParser parser = new CSSParser((uri, message) -> errors.add(message));
        String css = "p { color: violet; background-color: RebeccaPurple; border-top-color: lightgray; }";
        Stylesheet sheet = parser.parseStylesheet(null, AUTHOR, new StringReader(css));

        assertThat(errors).isEmpty();
        assertThat(sheet.contents()).hasSize(1);
        Ruleset ruleset = sheet.content(0);
        List<PropertyDeclaration> declarations = ruleset.getPropertyDeclarations();
        assertThat(declarations).hasSize(3);

        assertThat(colorOf(declarations, COLOR)).isEqualTo(new FSRGBColor(0xEE82EE));
        assertThat(colorOf(declarations, BACKGROUND_COLOR)).isEqualTo(new FSRGBColor(0x663399));
        assertThat(colorOf(declarations, BORDER_TOP_COLOR)).isEqualTo(new FSRGBColor(0xD3D3D3));
    }

    private static FSRGBColor colorOf(List<PropertyDeclaration> declarations, CSSName name) {
        return declarations.stream()
                .filter(d -> d.getCSSName() == name)
                .map(d -> (FSRGBColor) ((PropertyValue) d.getValue()).getFSColor())
                .findFirst()
                .orElseThrow();
    }
}
