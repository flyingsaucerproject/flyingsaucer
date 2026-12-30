package org.xhtmlrenderer.context;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.w3c.dom.Document;
import org.xhtmlrenderer.css.constants.CSSName;
import org.xhtmlrenderer.layout.SharedContext;
import org.xhtmlrenderer.resource.CSSResource;
import org.xhtmlrenderer.resource.XMLResource;
import org.xhtmlrenderer.simple.NoNamespaceHandler;
import org.xhtmlrenderer.simple.XHTMLPanel;
import org.xhtmlrenderer.simple.extend.XhtmlNamespaceHandler;
import org.xhtmlrenderer.swing.NaiveUserAgent;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

class RelativeStylesheetTest {
    private final RecordingUserAgent agent = new RecordingUserAgent();
    private final SharedContext context = new SharedContext(agent);

    @Test
    void sameRelativeLinkWithDifferentBaseUrls(@TempDir Path temp) throws IOException {
        checkSameNamedStylesheets(temp, "<link rel=\"stylesheet\" href=\"style.css\"/>");
    }

    @Test
    void sameRelativeImportWithDifferentBaseUrls(@TempDir Path temp) throws IOException {
        checkSameNamedStylesheets(temp, "<style>@import url(\"style.css\");</style>");
    }

    @Test
    void absoluteStylesheetUriIsNotResolved() {
        agent.stubbed = true;

        load("<link rel=\"stylesheet\" href=\"classpath:/css/style.css\"/>");

        assertThat(agent.requestedStylesheets).contains("classpath:/css/style.css");
        assertThat(agent.resolvedUris).doesNotContain("classpath:/css/style.css");
    }

    @Test
    void stylesheetForAnotherMediumIsNotResolved() {
        context.setMedia("screen");
        agent.setBaseURL("file:/base/");

        load("<link rel=\"stylesheet\" media=\"print\" href=\"print.css\"/>");

        assertThat(agent.resolvedUris).doesNotContain("print.css");
    }

    @Test
    void stylesheetWithoutHrefIsIgnored() {
        Document doc = XMLResource.load("""
                <?xml-stylesheet type="text/css"?>
                <root/>
                """).getDocument();

        assertThatCode(() ->
            context.getCss().setDocumentContext(context, new NoNamespaceHandler(), doc, new XHTMLPanel())
        ).doesNotThrowAnyException();
        assertThat(agent.requestedStylesheets).containsNull();
    }

    @ParameterizedTest
    @ValueSource(strings = {"classpath:", "classpath:/"})
    void importInsideClasspathStylesheet(String prefix) {
        String uri = prefix + "org/xhtmlrenderer/context/classpath-main.css";

        Document doc = load("<link rel=\"stylesheet\" href=\"" + uri + "\"/>");

        assertThat(agent.requestedStylesheets)
            .contains(uri, "classpath:/org/xhtmlrenderer/context/classpath-nested.css");
        var style = context.getCss().getCascadedStyle(doc.getDocumentElement(), false);
        assertThat(style.hasProperty(CSSName.WIDTH)).isTrue();
    }

    private void checkSameNamedStylesheets(Path temp, String head) throws IOException {
        for (String property : List.of("width", "height")) {
            Path dir = Files.createDirectory(temp.resolve(property));
            Files.writeString(dir.resolve("style.css"), "html { " + property + ": 42px }");
            agent.setBaseURL(dir.toUri().toString());

            Document doc = load(head);

            var style = context.getCss().getCascadedStyle(doc.getDocumentElement(), false);
            assertThat(style.hasProperty(CSSName.cssProperty(property))).as(property).isTrue();
        }
    }

    private Document load(String head) {
        Document doc = XMLResource.load("""
                <html xmlns="http://www.w3.org/1999/xhtml">
                  <head>%s</head>
                  <body />
                </html>
                """.formatted(head)).getDocument();
        context.getCss().setDocumentContext(context, new XhtmlNamespaceHandler(), doc, new XHTMLPanel());
        return doc;
    }

    private static class RecordingUserAgent extends NaiveUserAgent {
        private final List<String> resolvedUris = new ArrayList<>();
        private final List<String> requestedStylesheets = new ArrayList<>();
        private boolean stubbed;

        @Override
        public String resolveURI(String uri) {
            resolvedUris.add(uri);
            return super.resolveURI(uri);
        }

        @Override
        public CSSResource getCSSResource(String uri) {
            requestedStylesheets.add(uri);
            return stubbed ? new CSSResource(new ByteArrayInputStream("".getBytes(UTF_8))) : super.getCSSResource(uri);
        }
    }
}
