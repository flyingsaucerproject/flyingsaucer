package org.xhtmlrenderer.pdf;

import org.junit.jupiter.api.Test;
import org.xhtmlrenderer.render.PageBox;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * A height or min-height of the root adds the pages it reaches
 * (<a href="https://github.com/flyingsaucerproject/flyingsaucer/issues/802">#802</a>). The root applies its own
 * height after its children, so no page was created for it while the content was laid out.
 */
class RootHeightPageTest {
    private static final String STYLE = "@page { size: A4; margin: 36pt; } body { margin: 0; font: 10pt/1 serif; }";

    /** The case of the issue: the root is 900pt high, the page holds 769.89pt. */
    @Test
    void aMinimumHeightOfTheRootAddsAPage() {
        assertThat(pages("html { min-height: 900pt; }")).hasSize(2);
    }

    @Test
    void aHeightOfTheRootAddsAPage() {
        assertThat(pages("html { height: 900pt; }")).hasSize(2);
    }

    /** A height of the body was already measured while its content was laid out. */
    @Test
    void aMinimumHeightOfTheBodyAddsAPage() {
        assertThat(pages("body { min-height: 900pt; }")).hasSize(2);
    }

    /** A height which stays on the first page adds no page. */
    @Test
    void aHeightOfTheRootWhichFitsAddsNoPage() {
        assertThat(pages("html { height: 300pt; }")).hasSize(1);
        assertThat(pages("html { min-height: 300pt; }")).hasSize(1);
    }

    /** A height of the root which reaches two pages adds both. */
    @Test
    void aHeightOfTheRootWhichReachesTwoPagesAddsThem() {
        assertThat(pages("html { height: 1700pt; }")).hasSize(3);
    }

    /** The content still sets the page count where it is higher than the root. */
    @Test
    void theContentAboveTheHeightOfTheRootKeepsItsPages() {
        assertThat(pages("html { height: 300pt; }", "<div style='height: 1000pt'></div>")).hasSize(2);
    }

    /** The margin after the content adds no page, even where the root has a height. */
    @Test
    void aMarginBelowTheHeightOfTheRootAddsNoPage() {
        assertThat(pages("html { min-height: 400pt; }",
                "<div style='height: 700pt'></div><p style='margin: 0 0 100pt'>The last line</p>")).hasSize(1);
    }

    private static List<PageBox> pages(String css) {
        return pages(css, "<p style='margin: 0'>x</p>");
    }

    private static List<PageBox> pages(String css, String body) {
        ITextRenderer renderer = new ITextRenderer();
        renderer.setDocumentFromString(
                "<html><head><style>" + STYLE + css + "</style></head><body>" + body + "</body></html>");
        renderer.layout();
        return renderer.getRootBox().getLayer().getPages();
    }
}
