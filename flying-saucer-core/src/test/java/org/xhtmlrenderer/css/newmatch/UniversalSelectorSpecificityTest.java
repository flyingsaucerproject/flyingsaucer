package org.xhtmlrenderer.css.newmatch;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.xhtmlrenderer.context.StandardAttributeResolver;
import org.xhtmlrenderer.css.constants.CSSName;
import org.xhtmlrenderer.css.extend.lib.DOMTreeResolver;
import org.xhtmlrenderer.css.parser.CSSParser;
import org.xhtmlrenderer.css.sheet.Stylesheet;
import org.xhtmlrenderer.simple.NoNamespaceHandler;
import org.xml.sax.InputSource;

import javax.xml.parsers.DocumentBuilderFactory;
import java.io.StringReader;
import java.util.List;

import static java.util.Objects.requireNonNull;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.fail;
import static org.mockito.Mockito.mock;
import static org.xhtmlrenderer.css.sheet.StylesheetInfo.Origin.AUTHOR;

class UniversalSelectorSpecificityTest {
    private static final String BLOCK = "block";
    private static final String INLINE = "inline";

    /**
     * The first selector gets "display: block", the second one "display: inline".
     */
    @ParameterizedTest
    @CsvSource({
        "p,             *,              block",
        "*,             p,              inline",
        "*,             *,              inline",
        "p,             section *,      inline",
        "section p,     section *,      block",
        "section p,     * p,            block",
        "p,             * p,            inline",
        "p,             * > *,          block",
        "p,             h1 + *,         inline",
        "p,             |*,             block",
        "p,             *|*,            block",
        "*:last-child,  :last-child,    inline",
        ":last-child,   *:last-child,   inline",
        "p:last-child,  *:last-child,   block",
    })
    void universalSelectorHasNoSpecificity(String first, String second, String expectedDisplay) throws Exception {
        String css = "%s { display: %s; } %s { display: %s; }".formatted(first, BLOCK, second, INLINE);
        Stylesheet stylesheet = new CSSParser((uri, message) -> fail(message))
            .parseStylesheet(null, AUTHOR, new StringReader(css));
        Document document = DocumentBuilderFactory.newDefaultNSInstance()
            .newDocumentBuilder()
            .parse(new InputSource(new StringReader("<section><h1/><p/></section>")));
        Matcher matcher = new Matcher(new DOMTreeResolver(),
            new StandardAttributeResolver(new NoNamespaceHandler(), mock(), mock()),
            mock(), List.of(stylesheet), "print");

        Element p = (Element) requireNonNull(document.getElementsByTagName("p").item(0));

        assertThat(matcher.getCascadedStyle(p, true).getIdent(CSSName.DISPLAY)).hasToString(expectedDisplay);
    }
}
