package org.xhtmlrenderer.css.parser;

import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.xhtmlrenderer.context.StandardAttributeResolver;
import org.xhtmlrenderer.css.constants.CSSName;
import org.xhtmlrenderer.css.extend.AttributeResolver;
import org.xhtmlrenderer.css.extend.lib.DOMTreeResolver;
import org.xhtmlrenderer.css.newmatch.Selector;
import org.xhtmlrenderer.css.sheet.MediaRule;
import org.xhtmlrenderer.css.sheet.PageRule;
import org.xhtmlrenderer.css.sheet.PropertyDeclaration;
import org.xhtmlrenderer.css.sheet.Ruleset;
import org.xhtmlrenderer.css.sheet.Stylesheet;
import org.xhtmlrenderer.simple.NoNamespaceHandler;
import org.xml.sax.InputSource;

import javax.xml.parsers.DocumentBuilderFactory;
import java.io.IOException;
import java.io.StringReader;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.w3c.dom.css.CSSPrimitiveValue.CSS_DEG;
import static org.w3c.dom.css.CSSPrimitiveValue.CSS_GRAD;
import static org.w3c.dom.css.CSSPrimitiveValue.CSS_IDENT;
import static org.w3c.dom.css.CSSPrimitiveValue.CSS_NUMBER;
import static org.w3c.dom.css.CSSPrimitiveValue.CSS_PX;
import static org.w3c.dom.css.CSSPrimitiveValue.CSS_URI;
import static org.xhtmlrenderer.css.constants.CSSName.BACKGROUND_COLOR;
import static org.xhtmlrenderer.css.constants.CSSName.BACKGROUND_IMAGE;
import static org.xhtmlrenderer.css.constants.CSSName.BORDER_TOP_COLOR;
import static org.xhtmlrenderer.css.constants.CSSName.COLOR;
import static org.xhtmlrenderer.css.sheet.StylesheetInfo.Origin.AUTHOR;

class CSSParserTest {
    private final List<String> errors = new ArrayList<>();
    private final CSSParser parser = new CSSParser((uri, message) -> errors.add(message));

    @AfterEach
    void tearDown() {
        assertThat(errors).isEmpty();
    }

    @Test
    void rgba() throws IOException {
        Stylesheet stylesheet = parser.parseStylesheet(null, AUTHOR, new StringReader("""
            p {
                color: rgb(255, 165, 11);
                background-color: rgba(233, 99, 71, 0.5);
                border-top-color: rgba(-20, 255, 300, 1);
            }
            """));
        assertThat(stylesheet.contents()).hasSize(1);
        Ruleset ruleset = stylesheet.content(0);

        assertThat(ruleset.getPropertyDeclarations()).usingRecursiveComparison().isEqualTo(List.of(
            css(COLOR, new FSRGBColor(255, 165, 11)),
            css(BACKGROUND_COLOR, new FSRGBColor(233, 99, 71, 0.5f)),
            css(BORDER_TOP_COLOR, new FSRGBColor(0, 255, 255, 1.0f))
        ));
    }

    @ParameterizedTest
    @CsvSource(value = {
        " background.png                                             | /css/v1/sample.css                 | /css/v1/background.png",
        " background.png                                             | sample.css                         | background.png",
        " https://some.com/background.png                            | /css/v1/sample.css                 | https://some.com/background.png",
        " /img/background.png                                        | https://some.com/css/v1/sample.css | https://some.com/img/background.png",
        " /img/background.png                                        | /css/v1/sample.css                 | /img/background.png",
        // file: bases are hierarchical absolute; preserve the scheme colon (not file/...).
        " /img/background.png                                        | file:/css/v1/sample.css            | file:/img/background.png",
        " /img/background.png                                        | file:///css/v1/sample.css          | file:/img/background.png",
        " /img/background.png                                        | file://localhost/css/v1/sample.css | file://localhost/img/background.png",
        " data:image/svg+xml;charset=utf8,%3Csvg xmlns=              | /css/v1/sample.css                 | data:image/svg+xml;charset=utf8,%3Csvg xmlns=",
        " blob:https://site.com/258186e7-a0a1-40e5-bcf8-5ac35f965454 | /css/v1/sample.css                 | blob:https://site.com/258186e7-a0a1-40e5-bcf8-5ac35f965454",
        " blob:                                                      | /css/v1/sample.css                 | blob:",
        // Synthetic inline stylesheet keys are absolute (opaque) URIs but must not
        // rewrite server-relative resource paths (e.g. @font-face src in <style>).
        " /assets/fonts/MyFont.ttf                                   | inline:1                           | /assets/fonts/MyFont.ttf",
        " assets/fonts/MyFont.ttf                                    | inline:1                           | assets/fonts/MyFont.ttf",
        " /assets/fonts/MyFont.ttf                                   | style attribute                    | /assets/fonts/MyFont.ttf",
    }, delimiterString = "|")
    void imageUrl(String imageUrl, String cssUrl, String expectedFullImageUrl) throws IOException {
        String css = "div { background-image: url('%s') }".formatted(imageUrl);
        Stylesheet stylesheet = parser.parseStylesheet(cssUrl, AUTHOR, new StringReader(css));
        assertThat(stylesheet.contents()).hasSize(1);
        Ruleset ruleset = stylesheet.content(0);

        assertThat(ruleset.getPropertyDeclarations()).usingRecursiveComparison().isEqualTo(List.of(
            new PropertyDeclaration(BACKGROUND_IMAGE, new PropertyValue(CSS_URI, expectedFullImageUrl, "url('%s')".formatted(imageUrl)), false, AUTHOR)
        ));
    }

    @Test
    void fontFaceSrcKeepsServerRelativeUriAgainstInlineStylesheet() throws IOException {
        Stylesheet stylesheet = parser.parseStylesheet("inline:42", AUTHOR, new StringReader("""
            @font-face {
                font-family: 'MyFont';
                src: url('/assets/fonts/MyFont.ttf');
            }
            """));

        assertThat(stylesheet.getFontFaceRules()).hasSize(1);
        String src = stylesheet.getFontFaceRules().get(0)
                .getCalculatedStyle()
                .valueByName(CSSName.SRC)
                .asString();
        assertThat(src).isEqualTo("/assets/fonts/MyFont.ttf");
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "@keyframes spin { from { opacity: 0; } to { opacity: 1; } }",
        "@supports (display: grid) { p { color: red; } }",
        "@layer base, components;",
    })
    void unknownAtRuleDoesNotDropTheNextRule(String unknownAtRule) throws IOException {
        List<String> parserErrors = new ArrayList<>();
        CSSParser parser = new CSSParser((uri, message) -> parserErrors.add(message));

        Stylesheet page = parser.parseStylesheet(null, AUTHOR, new StringReader(unknownAtRule + " @page { size: A4 landscape; }"));
        assertThat(page.getContents()).hasSize(1).hasOnlyElementsOfType(PageRule.class);

        Stylesheet media = parser.parseStylesheet(null, AUTHOR, new StringReader(unknownAtRule + " @media print { p { color: blue; } }"));
        assertThat(media.getContents()).hasSize(1).hasOnlyElementsOfType(MediaRule.class);

        Stylesheet fontFace = parser.parseStylesheet(null, AUTHOR, new StringReader(unknownAtRule + " @font-face { font-family: 'MyFont'; }"));
        assertThat(fontFace.getFontFaceRules()).hasSize(1);

        Stylesheet ruleset = parser.parseStylesheet(null, AUTHOR, new StringReader(unknownAtRule + " p { color: blue; }"));
        assertThat(ruleset.getContents()).hasSize(1).hasOnlyElementsOfType(Ruleset.class);

        assertThat(parserErrors).hasSize(4).allMatch(error -> error.startsWith("Invalid at-rule"));
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "@media print { %s p { color: blue; } }",
        "@media print { p { color: blue; } %s }",
    })
    void unknownAtRuleInsideMediaDoesNotDropOtherRules(String css) throws IOException {
        for (String unknownAtRule : List.of("@layer x;", "@layer x { a { color: red; } }", "@supports (display: grid) { a { color: red; } }")) {
            assertUnknownAtRuleInsideMediaIsSkipped(css.formatted(unknownAtRule));
        }
    }

    @Test
    void unknownAtRuleInsideMediaEndsAtTheClosingBrace() throws IOException {
        assertUnknownAtRuleInsideMediaIsSkipped("@media print { p { color: blue; } @layer x }");
    }

    private static void assertUnknownAtRuleInsideMediaIsSkipped(String css) throws IOException {
        List<String> parserErrors = new ArrayList<>();
        CSSParser parser = new CSSParser((uri, message) -> parserErrors.add(message));

        Stylesheet stylesheet = parser.parseStylesheet(null, AUTHOR, new StringReader(css + " h1 { color: green; }"));

        assertThat(stylesheet.getContents()).as(css).hasExactlyElementsOfTypes(MediaRule.class, Ruleset.class);
        assertThat(((MediaRule) stylesheet.getContents().get(0)).getContents()).as(css).hasSize(1);
        assertThat(parserErrors).as(css).hasSize(1).allMatch(error -> error.startsWith("Invalid at-rule"));
    }

    @Test
    void severalUnknownAtRulesInARow() throws IOException {
        List<String> parserErrors = new ArrayList<>();
        CSSParser parser = new CSSParser((uri, message) -> parserErrors.add(message));

        Stylesheet stylesheet = parser.parseStylesheet(null, AUTHOR, new StringReader("""
            @layer base;
            @-webkit-keyframes spin { to { opacity: 1; } }
            @keyframes spin { to { opacity: 1; } }
            @page { margin: 1cm; }
            p { color: blue; }
            @keyframes last { to { opacity: 1; } }
            """));
        assertThat(stylesheet.getContents()).hasExactlyElementsOfTypes(PageRule.class, Ruleset.class);

        assertThat(parserErrors).hasSize(4).allMatch(error -> error.startsWith("Invalid at-rule"));
    }

    @ParameterizedTest
    @CsvSource({
        "zh-Hant, zh-Hant, true",
        "zh-Hant, zh-Hant-TW, true",
        "zh-Hant, zh-Hantx, false",
        "zh-Hant, zh, false",
        "zh-Hant, -, false",
        "en, en, true",
        "en, en-US, true",
        "en, english, false",
        "en, -en, false"
    })
    void dashMatchAttributeSelector(String value, String title, boolean expected) throws Exception {
        String css = "[title|='%s'] { color: red; }".formatted(value);
        Stylesheet stylesheet = parser.parseStylesheet(null, AUTHOR, new StringReader(css));
        Ruleset ruleset = stylesheet.content(0);
        Selector selector = ruleset.getFSSelectors().get(0);
        Document document = DocumentBuilderFactory.newDefaultInstance().newDocumentBuilder().newDocument();
        Element element = document.createElement("p");
        element.setAttribute("title", title);

        assertThat(selector.matches(element, domAttributeResolver(), new DOMTreeResolver())).isEqualTo(expected);
    }

    @Test
    void hasPseudoClassParsesAndMatches() throws Exception {
        Stylesheet stylesheet = parser.parseStylesheet(null, AUTHOR, new StringReader("""
            section:has(> p.note) { color: red; }
            article:has(+ article.highlight) { color: blue; }
            """));

        Ruleset first = stylesheet.content(0);
        Ruleset second = stylesheet.content(1);
        Selector firstSelector = first.getFSSelectors().get(0);
        Selector secondSelector = second.getFSSelectors().get(0);

        Document document = DocumentBuilderFactory.newDefaultInstance()
                .newDocumentBuilder()
                .parse(new InputSource(new StringReader("""
                    <root>
                      <section id='has-child'><p class='note'>x</p></section>
                      <section id='no-child'><p>x</p></section>
                      <article id='a1'/>
                      <article id='a2' class='highlight'/>
                    </root>
                    """)));

        Element hasChild = elementById(document, "has-child");
        Element noChild = elementById(document, "no-child");
        Element a1 = elementById(document, "a1");
        Element a2 = elementById(document, "a2");

        AttributeResolver attributes = domAttributeResolver();
        DOMTreeResolver treeResolver = new DOMTreeResolver();

        assertThat(firstSelector.matches(hasChild, attributes, treeResolver)).isTrue();
        assertThat(firstSelector.matches(noChild, attributes, treeResolver)).isFalse();
        assertThat(secondSelector.matches(a1, attributes, treeResolver)).isTrue();
        assertThat(secondSelector.matches(a2, attributes, treeResolver)).isFalse();
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
        h1 /* c */ {}                  | h1 {}
        h1 /* c */{}                   | h1 {}
        h1/* c */ {}                   | h1 {}
        h1 /* c */ /* d */ {}          | h1 {}
        h1 /* c */ , h2 /* d */ {}     | h1, h2 {}
        h1, /* c */ h2 {}              | h1, h2 {}
        h1 /* c */ p {}                | h1 p {}
        h1 /* c */p {}                 | h1 p {}
        h1/* c */ p {}                 | h1 p {}
        h1 /* c */ :first-child {}     | h1 :first-child {}
        h1 /* c */ > p {}              | h1 > p {}
        h1 > /* c */ p {}              | h1 > p {}
        h1 /* c */ + /* d */ p {}      | h1 + p {}
        ul /* c */ > li /* d */ a {}   | ul > li a {}
        div:has(h1 /* c */ p) {}       | div:has(h1 p) {}
        div:has(h1 /* c */ > p) {}     | div:has(h1 > p) {}
        div:has(p /* c */) {}          | div:has(p) {}
        div:has(p/* c */ ) {}          | div:has(p) {}
        div:has(p /* c */ ) {}         | div:has(p) {}
        div:has(p /* c */ , a) {}      | div:has(p, a) {}
        div:has(> p /* c */ ) {}       | div:has(> p) {}
        """)
    void commentInSelectorDoesNotChangeIt(String withComment, String withoutComment) throws IOException {
        assertThat(parseSelectors(withComment))
            .usingRecursiveComparison()
            .ignoringFieldsMatchingRegexes(".*_parent", ".*_pos", ".*selectorID")
            .isEqualTo(parseSelectors(withoutComment));
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
        div:has(p ) {}         | div:has(p) {}
        div:has( p ) {}        | div:has(p) {}
        div:has(p , a ) {}     | div:has(p, a) {}
        div:has(h1 > p ) {}    | div:has(h1 > p) {}
        """)
    void whitespaceBeforeEndOfHasDoesNotChangeIt(String selector, String equivalent) throws IOException {
        assertThat(parseSelectors(selector))
            .usingRecursiveComparison()
            .ignoringFieldsMatchingRegexes(".*_parent", ".*_pos", ".*selectorID")
            .isEqualTo(parseSelectors(equivalent));
    }

    @ParameterizedTest
    @ValueSource(strings = {"|p", "section |p", "section > |p", "h1 + |p", "section /* c */ > |p"})
    void selectorWithoutNamespace(String css) throws Exception {
        Selector selector = parseSelectors(css + " {}").get(0);
        Selector last = selector.getChainedSelector() == null ? selector : selector.getChainedSelector();
        Document document = parseWithNamespaces("""
            <section xmlns:x="urn:x"><h1 id="title"/><p id="plain"/><h1/><x:p id="namespaced"/></section>
            """);

        assertThat(last.matches(elementById(document, "plain"), domAttributeResolver(), new DOMTreeResolver())).isTrue();
        assertThat(last.matches(elementById(document, "namespaced"), domAttributeResolver(), new DOMTreeResolver())).isFalse();
        assertThat(last.matches(elementById(document, "title"), domAttributeResolver(), new DOMTreeResolver())).isFalse();
    }

    @Test
    void selectorWithoutNamespaceIgnoresDefaultNamespace() throws Exception {
        Stylesheet stylesheet = parser.parseStylesheet(null, AUTHOR, new StringReader("""
            @namespace "urn:x";
            p { color: red; }
            |p { color: blue; }
            """));
        Selector defaultNamespace = stylesheet.<Ruleset>content(0).getFSSelectors().get(0);
        Selector noNamespace = stylesheet.<Ruleset>content(1).getFSSelectors().get(0);
        Document document = parseWithNamespaces("""
            <section xmlns:x="urn:x"><p id="plain"/><x:p id="namespaced"/></section>
            """);
        Element plain = elementById(document, "plain");
        Element namespaced = elementById(document, "namespaced");

        assertThat(defaultNamespace.matches(plain, domAttributeResolver(), new DOMTreeResolver())).isFalse();
        assertThat(defaultNamespace.matches(namespaced, domAttributeResolver(), new DOMTreeResolver())).isTrue();
        assertThat(noNamespace.matches(plain, domAttributeResolver(), new DOMTreeResolver())).isTrue();
        assertThat(noNamespace.matches(namespaced, domAttributeResolver(), new DOMTreeResolver())).isFalse();
    }

    @ParameterizedTest
    @CsvSource({
        "*,             true,  true",
        "|*,            true,  false",
        "section > |*,  true,  false",
        "*|*,           true,  true",
        "*|p,           true,  true",
        "x|*,           false, true",
        "x|p,           false, true",
        ".note,         true,  true",
    })
    void namespaceOfSelector(String css, boolean matchesPlain, boolean matchesNamespaced) throws Exception {
        assertNamespaceMatching("@namespace x 'urn:x';", css, matchesPlain, matchesNamespaced);
    }

    @ParameterizedTest
    @CsvSource({
        "*,             false, true",
        "p,             false, true",
        "|*,            true,  false",
        "*|*,           true,  true",
        "*|p,           true,  true",
    })
    void namespaceOfSelectorWithDefaultNamespace(String css, boolean matchesPlain, boolean matchesNamespaced) throws Exception {
        assertNamespaceMatching("@namespace 'urn:x';", css, matchesPlain, matchesNamespaced);
    }

    private void assertNamespaceMatching(String namespaceRule, String css, boolean matchesPlain, boolean matchesNamespaced) throws Exception {
        Stylesheet stylesheet = parser.parseStylesheet(null, AUTHOR, new StringReader(namespaceRule + css + " { color: red; }"));
        Selector selector = stylesheet.<Ruleset>content(0).getFSSelectors().get(0);
        Selector last = selector.getChainedSelector() == null ? selector : selector.getChainedSelector();
        Document document = parseWithNamespaces("""
            <section xmlns:x="urn:x"><p id="plain" class="note"/><x:p id="namespaced" class="note"/></section>
            """);

        assertThat(last.matches(elementById(document, "plain"), domAttributeResolver(), new DOMTreeResolver())).isEqualTo(matchesPlain);
        assertThat(last.matches(elementById(document, "namespaced"), domAttributeResolver(), new DOMTreeResolver())).isEqualTo(matchesNamespaced);
    }

    @ParameterizedTest
    @ValueSource(strings = {"[|href]", "[|href='a']", "[|href^='a']"})
    void attributeWithoutNamespace(String css) throws Exception {
        Selector selector = parseSelectors(css + " {}").get(0);
        Document document = parseWithNamespaces("""
            <section xmlns:x="urn:x"><p id="plain" href="a"/><p id="namespaced" x:href="a"/></section>
            """);
        AttributeResolver attributes = new StandardAttributeResolver(new NoNamespaceHandler(), mock(), mock());

        assertThat(selector.matches(elementById(document, "plain"), attributes, new DOMTreeResolver())).isTrue();
        assertThat(selector.matches(elementById(document, "namespaced"), attributes, new DOMTreeResolver())).isFalse();
    }

    private static Document parseWithNamespaces(String xml) throws Exception {
        return DocumentBuilderFactory.newDefaultNSInstance()
            .newDocumentBuilder()
            .parse(new InputSource(new StringReader(xml)));
    }

    @Test
    void commentAfterSelectorInsideMedia() throws IOException {
        Stylesheet stylesheet = parser.parseStylesheet(null, AUTHOR, new StringReader("""
            @media print {
                h1 /* title */ { color: red; }
                p { color: blue; }
            }
            """));

        MediaRule mediaRule = stylesheet.content(0);
        assertThat(mediaRule.getContents())
            .flatExtracting(Ruleset::getFSSelectors)
            .extracting(Selector::toString)
            .containsExactly("Selector{h1}", "Selector{p}");
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "h1 > /* c */ { color: red; }",
        "h1 /* c */ + , p { color: red; }",
        "h1 /* c */ > > p { color: red; }",
        "h1, /* c */ { color: red; }",
        "div:has(p /* c */ > ) { color: red; }",
        "div:has( /* c */ ) { color: red; }",
        "div:has(p,) { color: red; }",
        "div:has(p, ) { color: red; }",
        "div:has(p /* c */ ,) { color: red; }",
    })
    void commentDoesNotMakeInvalidSelectorValid(String css) throws IOException {
        List<String> parserErrors = new ArrayList<>();
        CSSParser parser = new CSSParser((uri, message) -> parserErrors.add(message));

        Stylesheet stylesheet = parser.parseStylesheet(null, AUTHOR, new StringReader(css + " h2 { color: green; }"));

        assertThat(stylesheet.contents()).hasSize(1);
        assertThat(parserErrors).hasSize(1);
    }

    private List<Selector> parseSelectors(String rule) throws IOException {
        Stylesheet stylesheet = parser.parseStylesheet(null, AUTHOR, new StringReader(rule.replace("{}", "{ color: red; }")));
        assertThat(stylesheet.contents()).as(rule).hasSize(1);
        Ruleset ruleset = stylesheet.content(0);
        return ruleset.getFSSelectors();
    }

    @Test
    void parsesMultiColumnProperties() throws IOException {
        Stylesheet stylesheet = parser.parseStylesheet(null, AUTHOR, new StringReader("""
            div {
                column-count: 3;
                column-gap: 24px;
                column-width: 180px;
            }
            """));
        Ruleset ruleset = stylesheet.content(0);
        List<PropertyDeclaration> declarations = ruleset.getPropertyDeclarations();

        assertThat(declarations).hasSize(3);
        assertThat(declarations.get(0).getCSSName()).isEqualTo(CSSName.COLUMN_COUNT);
        assertThat(declarations.get(0).getValue().getPrimitiveType()).isEqualTo(CSS_NUMBER);
        assertThat(declarations.get(0).getValue().getFloatValue(CSS_NUMBER)).isEqualTo(3f);

        assertThat(declarations.get(1).getCSSName()).isEqualTo(CSSName.COLUMN_GAP);
        assertThat(declarations.get(1).getValue().getPrimitiveType()).isEqualTo(CSS_PX);
        assertThat(declarations.get(1).getValue().getFloatValue(CSS_PX)).isEqualTo(24f);

        assertThat(declarations.get(2).getCSSName()).isEqualTo(CSSName.COLUMN_WIDTH);
        assertThat(declarations.get(2).getValue().getPrimitiveType()).isEqualTo(CSS_PX);
        assertThat(declarations.get(2).getValue().getFloatValue(CSS_PX)).isEqualTo(180f);
    }

    @Test
    void expandsColumnsShorthand() throws IOException {
        Stylesheet stylesheet = parser.parseStylesheet(null, AUTHOR, new StringReader("""
            div { columns: 12em 4; }
            """));
        Ruleset ruleset = stylesheet.content(0);
        List<PropertyDeclaration> declarations = ruleset.getPropertyDeclarations();

        assertThat(declarations).hasSize(2);
        assertThat(declarations.get(0).getCSSName()).isEqualTo(CSSName.COLUMN_WIDTH);
        assertThat(declarations.get(1).getCSSName()).isEqualTo(CSSName.COLUMN_COUNT);
        assertThat(declarations.get(1).getValue().getPrimitiveType()).isEqualTo(CSS_NUMBER);
        assertThat(declarations.get(1).getValue().getFloatValue(CSS_NUMBER)).isEqualTo(4f);
    }

    @Test
    void expandsColumnsShorthandWithSingleValue() throws IOException {
        Stylesheet stylesheet = parser.parseStylesheet(null, AUTHOR, new StringReader("""
            div { columns: 3; }
            """));
        Ruleset ruleset = stylesheet.content(0);
        List<PropertyDeclaration> declarations = ruleset.getPropertyDeclarations();

        assertThat(declarations).hasSize(2);
        assertThat(declarations.get(0).getCSSName()).isEqualTo(CSSName.COLUMN_WIDTH);
        assertThat(declarations.get(0).getValue().getPrimitiveType()).isEqualTo(CSS_IDENT);
        assertThat(declarations.get(0).getValue().getCssText()).isEqualTo("auto");
        assertThat(declarations.get(1).getCSSName()).isEqualTo(CSSName.COLUMN_COUNT);
        assertThat(declarations.get(1).getValue().getPrimitiveType()).isEqualTo(CSS_NUMBER);
        assertThat(declarations.get(1).getValue().getFloatValue(CSS_NUMBER)).isEqualTo(3f);
    }

    @Test
    void parsesTransformFunctionsAndAngleUnits() throws IOException {
        Stylesheet stylesheet = parser.parseStylesheet(null, AUTHOR, new StringReader("""
            div {
                transform: translate(10px, 20%) rotate(0.25turn) skewX(50grad);
                transform-origin: right bottom;
            }
            """));
        Ruleset ruleset = stylesheet.content(0);
        List<PropertyDeclaration> declarations = ruleset.getPropertyDeclarations();

        assertThat(declarations).hasSize(2);
        assertThat(declarations.get(0).getCSSName()).isEqualTo(CSSName.TRANSFORM);
        assertThat(declarations.get(1).getCSSName()).isEqualTo(CSSName.TRANSFORM_ORIGIN);

        List<PropertyValue> functions = ((PropertyValue) declarations.get(0).getValue()).getValues();
        assertThat(functions).hasSize(3);
        // Function names are lower-cased by the tokenizer (CSS identifiers are case-insensitive).
        assertThat(functions.stream().map(v -> v.getFunction().getName()))
                .containsExactly("translate", "rotate", "skewx");

        // "turn" has no dedicated DOM unit, so it's normalized to degrees while parsing: 0.25turn == 90deg
        PropertyValue rotateAngle = functions.get(1).getFunction().getParameters().get(0);
        assertThat(rotateAngle.getPrimitiveType()).isEqualTo(CSS_DEG);
        assertThat(rotateAngle.getFloatValue()).isEqualTo(90f);

        PropertyValue skewAngle = functions.get(2).getFunction().getParameters().get(0);
        assertThat(skewAngle.getPrimitiveType()).isEqualTo(CSS_GRAD);
        assertThat(skewAngle.getFloatValue()).isEqualTo(50f);

        List<PropertyValue> origin = ((PropertyValue) declarations.get(1).getValue()).getValues();
        assertThat(origin.get(0).getFloatValue()).isEqualTo(100f); // right
        assertThat(origin.get(1).getFloatValue()).isEqualTo(100f); // bottom
    }

    @Test
    void parsesTurnAsANonFirstFunctionArgument() throws IOException {
        // A DIMENSION token (like "turn") appearing after a comma, rather than as the first
        // argument, is a separate code path in expr() from the one exercised above.
        Stylesheet stylesheet = parser.parseStylesheet(null, AUTHOR, new StringReader("""
            div { transform: skew(50grad, 0.25turn); }
            """));
        Ruleset ruleset = stylesheet.content(0);
        List<PropertyDeclaration> declarations = ruleset.getPropertyDeclarations();

        assertThat(declarations).hasSize(1);
        List<PropertyValue> functions = ((PropertyValue) declarations.get(0).getValue()).getValues();
        List<PropertyValue> args = functions.get(0).getFunction().getParameters();

        assertThat(args.get(0).getPrimitiveType()).isEqualTo(CSS_GRAD);
        assertThat(args.get(1).getPrimitiveType()).isEqualTo(CSS_DEG);
        assertThat(args.get(1).getFloatValue()).isEqualTo(90f);
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
        // CSS source     | expected string
        " \\\\            | \\",
        " a\\\\b          | a\\b",
        " C:\\\\dir       | C:\\dir",
        " x\\\\\\\\y      | x\\\\y",
        " \\\\41          | \\41",
        " \\41 B          | AB",
        " say \\\"hi\\\"  | say \"hi\"",
    })
    void escapedCharactersInString(String css, String expected) throws IOException {
        Stylesheet stylesheet = parser.parseStylesheet(null, AUTHOR, new StringReader(
            "p:before { content: \"" + css + "\"; }"));
        Ruleset ruleset = stylesheet.content(0);
        List<PropertyDeclaration> declarations = ruleset.getPropertyDeclarations();

        assertThat(declarations).hasSize(1);
        List<PropertyValue> values = ((PropertyValue) declarations.get(0).getValue()).getValues();
        assertThat(values).extracting(PropertyValue::getStringValue).containsExactly(expected);
    }

    @Test
    void importWithEscapedBackslashIsReportedAndSkipped() throws IOException {
        Stylesheet stylesheet = parser.parseStylesheet("inline:1", AUTHOR, new StringReader("""
            @import "css\\\\print.css";
            p { color: rgb(255, 0, 0) }
            """));

        assertThat(errors).hasSize(1);
        assertThat(errors.get(0)).contains("Invalid URL", "css\\print.css");
        errors.clear();

        assertThat(stylesheet.getImportRules()).isEmpty();
        assertThat(stylesheet.contents()).hasSize(1);
        Ruleset ruleset = stylesheet.content(0);
        assertThat(ruleset.getPropertyDeclarations()).usingRecursiveComparison().isEqualTo(List.of(
            css(COLOR, new FSRGBColor(255, 0, 0))
        ));
    }

    private static PropertyDeclaration css(CSSName property, FSRGBColor color) {
        return new PropertyDeclaration(property, new PropertyValue(color), false, AUTHOR);
    }

    private static Element elementById(Document document, String id) {
        Node node = document.getDocumentElement().getFirstChild();
        while (node != null) {
            if (node.getNodeType() == Node.ELEMENT_NODE) {
                Element element = (Element) node;
                if (id.equals(element.getAttribute("id"))) {
                    return element;
                }
            }
            node = node.getNextSibling();
        }
        throw new IllegalArgumentException("Element with id '%s' not found".formatted(id));
    }

    private static AttributeResolver domAttributeResolver() {
        return new AttributeResolver() {
            @Nullable
            @Override
            public String getAttributeValue(Node e, String attrName) {
                return e instanceof Element element && element.hasAttribute(attrName) ? element.getAttribute(attrName) : null;
            }

            @Nullable
            @Override
            public String getAttributeValue(Node e, String namespaceURI, String attrName) {
                return getAttributeValue(e, attrName);
            }

            @Nullable
            @Override
            public String getClass(Node e) {
                return getAttributeValue(e, "class");
            }

            @Nullable
            @Override
            public String getID(Node e) {
                return getAttributeValue(e, "id");
            }

            @Nullable
            @Override
            public String getNonCssStyling(Node e) {
                return null;
            }

            @Nullable
            @Override
            public String getElementStyling(Node e) {
                return null;
            }

            @Nullable
            @Override
            public String getLang(Node e) {
                return getAttributeValue(e, "lang");
            }

            @Override
            public boolean isLink(Node e) {
                return false;
            }

            @Override
            public boolean isVisited(Node e) {
                return false;
            }

            @Override
            public boolean isHover(Node e) {
                return false;
            }

            @Override
            public boolean isActive(Node e) {
                return false;
            }

            @Override
            public boolean isFocus(Node e) {
                return false;
            }
        };
    }
}
