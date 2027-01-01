package org.xhtmlrenderer.context;

import org.junit.jupiter.api.Test;
import org.w3c.dom.Document;
import org.xhtmlrenderer.css.constants.CSSName;
import org.xhtmlrenderer.css.constants.IdentValue;
import org.xhtmlrenderer.layout.SharedContext;
import org.xhtmlrenderer.resource.CSSResource;
import org.xhtmlrenderer.resource.XMLResource;
import org.xhtmlrenderer.simple.XHTMLPanel;
import org.xhtmlrenderer.simple.extend.XhtmlNamespaceHandler;
import org.xhtmlrenderer.swing.NaiveUserAgent;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class DefaultStylesheetTest {
    private final BlockingUserAgent agent = new BlockingUserAgent();
    private final SharedContext context = new SharedContext(agent);

    @Test
    void isAppliedEvenIfUserAgentBlocksAllStylesheets() {
        Document doc = XMLResource.load("""
                <html xmlns="http://www.w3.org/1999/xhtml">
                  <head><link rel="stylesheet" href="https://example.com/style.css"/></head>
                  <body/>
                </html>
                """).getDocument();

        context.getCss().setDocumentContext(context, new XhtmlNamespaceHandler(), doc, new XHTMLPanel());

        var style = context.getCss().getCascadedStyle(doc.getDocumentElement(), false);
        assertThat(style.getIdent(CSSName.DISPLAY)).isEqualTo(IdentValue.BLOCK);
        assertThat(agent.requestedStylesheets).containsExactly("https://example.com/style.css");
    }

    private static class BlockingUserAgent extends NaiveUserAgent {
        private final List<String> requestedStylesheets = new ArrayList<>();

        @Override
        public CSSResource getCSSResource(String uri) {
            requestedStylesheets.add(uri);
            return new CSSResource(null);
        }
    }
}
