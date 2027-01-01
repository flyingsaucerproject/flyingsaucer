package org.xhtmlrenderer.simple.extend;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.MockedStatic;
import org.xhtmlrenderer.context.StylesheetFactoryImpl;
import org.xhtmlrenderer.css.sheet.Ruleset;
import org.xhtmlrenderer.css.sheet.Stylesheet;
import org.xhtmlrenderer.css.sheet.StylesheetInfo;
import org.xhtmlrenderer.swing.NaiveUserAgent;
import org.xhtmlrenderer.util.Configuration;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static java.nio.charset.StandardCharsets.ISO_8859_1;
import static java.util.Objects.requireNonNull;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.mockStatic;
import static org.xhtmlrenderer.css.sheet.StylesheetInfo.Origin.AUTHOR;
import static org.xhtmlrenderer.css.sheet.StylesheetInfo.mediaTypes;

/**
 * Setting "xr.stylesheets.charset-name" applies to files, but not to CSS that is already a text.
 */
class StylesheetCharsetTest {
    private static final String CSS = "p { font-family: \"Café\" }";

    private final StylesheetFactoryImpl factory = new StylesheetFactoryImpl(new NaiveUserAgent());
    private MockedStatic<Configuration> configuration;

    @BeforeEach
    void setUp() {
        configuration = mockStatic(Configuration.class, CALLS_REAL_METHODS);
        configuration.when(() -> Configuration.valueFor("xr.stylesheets.charset-name", "UTF-8")).thenReturn("ISO-8859-1");
    }

    @AfterEach
    void tearDown() {
        configuration.close();
    }

    @Test
    void inlineStylesheet() {
        assertThat(fontFamily(new StylesheetInfo(AUTHOR, "inline:1", mediaTypes(""), CSS))).contains("Café");
    }

    @Test
    void externalStylesheet(@TempDir Path dir) throws IOException {
        Path file = Files.writeString(dir.resolve("style.css"), CSS, ISO_8859_1);

        assertThat(fontFamily(new StylesheetInfo(AUTHOR, file.toUri().toString(), mediaTypes(""), null))).contains("Café");
    }

    @Test
    void defaultStylesheet(@TempDir Path dir) throws IOException {
        Path file = Files.writeString(dir.resolve("XhtmlNamespaceHandler.css"), CSS, ISO_8859_1);

        assertThat(XhtmlCssOnlyNamespaceHandler.readDefaultStylesheet(file.toUri().toURL())).isEqualTo(CSS);
    }

    private String fontFamily(StylesheetInfo info) {
        Stylesheet stylesheet = requireNonNull(factory.getStylesheet(info));
        Ruleset ruleset = (Ruleset) stylesheet.getContents().get(0);
        return ruleset.getPropertyDeclarations().get(0).getValue().getCssText();
    }
}
