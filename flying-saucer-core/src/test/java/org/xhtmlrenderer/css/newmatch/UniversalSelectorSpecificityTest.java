package org.xhtmlrenderer.css.newmatch;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.xhtmlrenderer.context.StandardAttributeResolver;
import org.xhtmlrenderer.css.constants.IdentValue;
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
import static org.xhtmlrenderer.css.constants.CSSName.DISPLAY;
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
        String css = twoRules(first, second);

        assertThat(displayOf("p", css, "<section><h1/><p/></section>")).hasToString(expectedDisplay);
    }

    @ParameterizedTest
    @CsvSource({
        "p,    x|*,  block",
        "x|*,  p,    inline",
        "x|*,  *,    inline",
        "x|p,  x|*,  block",
    })
    void universalSelectorWithNamespaceHasNoSpecificity(String first, String second, String expectedDisplay) throws Exception {
        String css = "@namespace x 'urn:x'; " + twoRules(first, second);

        assertThat(displayOf("p", css, "<section xmlns='urn:x'><p/></section>")).hasToString(expectedDisplay);
    }

    @ParameterizedTest
    @CsvSource({
        "section:has(*),    section,         inline",
        "section,           section:has(*),  inline",
        "section:has(p),    section,         block",
        "section:has(p),    section:has(*),  block",
        "section:has(* p),  section:has(p),  inline",
    })
    void universalSelectorInsideHasHasNoSpecificity(String first, String second, String expectedDisplay) throws Exception {
        String css = twoRules(first, second);

        assertThat(displayOf("section", css, "<section><div><p/></div></section>")).hasToString(expectedDisplay);
    }

    private static String twoRules(String first, String second) {
        return "%s { display: %s; } %s { display: %s; }".formatted(first, BLOCK, second, INLINE);
    }

    private static IdentValue displayOf(String tagName, String css, String xml) throws Exception {
        Stylesheet stylesheet = new CSSParser((uri, message) -> fail(message))
            .parseStylesheet(null, AUTHOR, new StringReader(css));
        Document document = DocumentBuilderFactory.newDefaultNSInstance()
            .newDocumentBuilder()
            .parse(new InputSource(new StringReader(xml)));
        Matcher matcher = new Matcher(new DOMTreeResolver(),
            new StandardAttributeResolver(new NoNamespaceHandler(), mock(), mock()),
            mock(), List.of(stylesheet), "print");
        Element element = (Element) requireNonNull(document.getElementsByTagName(tagName).item(0));

        return matcher.getCascadedStyle(element, true).getIdent(DISPLAY);
    }
}
