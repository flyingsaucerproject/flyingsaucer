package org.xhtmlrenderer.css.parser;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.xhtmlrenderer.css.sheet.StylesheetInfo;

import java.io.IOException;
import java.io.StringReader;

import static org.assertj.core.api.Assertions.assertThat;
import static org.xhtmlrenderer.css.sheet.StylesheetInfo.Origin.AUTHOR;

class ImportRuleTest {
    private final CSSParser parser = new CSSParser((uri, message) -> {
        throw new AssertionError(uri + ": " + message);
    });

    @ParameterizedTest
    @CsvSource(quoteCharacter = '`', textBlock = """
        classpath:css/main.css,     "nested.css",             classpath:/css/nested.css
        classpath:css/main.css,     "../nested.css",          classpath:/nested.css
        classpath:css/main.css,     "/nested.css",            classpath:/nested.css
        classpath:css/main.css,     url("nested.css"),        classpath:css/nested.css
        classpath:css/main.css,     "http://host/nested.css", http://host/nested.css
        classpath:main.css,         "nested.css",             classpath:/nested.css
        classpath:main.css,         url("nested.css"),        classpath:/nested.css
        classpath:/css/main.css,    "nested.css",             classpath:/css/nested.css
        http://host/css/main.css,   "nested.css",             http://host/css/nested.css
        inline:1,                   "nested.css",             nested.css
        """)
    void resolvesImportAgainstStylesheet(String stylesheetUri, String imported, String expected) throws IOException {
        var stylesheet = parser.parseStylesheet(stylesheetUri, AUTHOR, new StringReader("@import " + imported + ";"));

        assertThat(stylesheet.getImportRules()).extracting(StylesheetInfo::getUri).containsExactly(expected);
    }
}
