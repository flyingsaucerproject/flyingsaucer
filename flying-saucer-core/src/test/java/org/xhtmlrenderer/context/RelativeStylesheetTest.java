package org.xhtmlrenderer.context;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.xhtmlrenderer.css.constants.CSSName;
import org.xhtmlrenderer.layout.SharedContext;
import org.xhtmlrenderer.resource.XMLResource;
import org.xhtmlrenderer.simple.XHTMLPanel;
import org.xhtmlrenderer.simple.extend.XhtmlNamespaceHandler;
import org.xhtmlrenderer.swing.NaiveUserAgent;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertTrue;

class RelativeStylesheetTest {
    @Test
    void sameRelativeLinkWithDifferentBaseUrls(@TempDir Path temp) throws IOException {
        var agent = new NaiveUserAgent();
        var context = new SharedContext(agent);
        var ui = new XHTMLPanel();
        for (String property : new String[]{"width", "height"}) {
            Path dir = Files.createDirectory(temp.resolve(property));
            Files.writeString(dir.resolve("style.css"), "html { " + property + ": 42px }");
            agent.setBaseURL(dir.toUri().toString());
            var doc = XMLResource.load("""
                    <html xmlns="http://www.w3.org/1999/xhtml">
                      <head><link rel="stylesheet" href="style.css" /></head>
                      <body />
                    </html>
                    """).getDocument();
            context.getCss().setDocumentContext(context, new XhtmlNamespaceHandler(), doc, ui);
            var style = context.getCss().getCascadedStyle(doc.getDocumentElement(), false);
            assertTrue(style.hasProperty(CSSName.cssProperty(property)), property);
        }
    }
}
