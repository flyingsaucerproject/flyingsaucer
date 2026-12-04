package org.xhtmlrenderer.pdf;

import com.codeborne.pdftest.PDF;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;

import static com.codeborne.pdftest.assertj.Assertions.assertThat;

/**
 * {@code target-counter(attr(href), page)} must resolve page numbers relative to the
 * page sequence ({@code -fs-page-sequence: start}) of the target's page, i.e. it must show
 * the same number as {@code counter(page)} prints on that page.
 */
public class PageSequenceTargetCounterTest {
    private static final String STYLE = """
        <style>
          @page { size: A5; margin: 20mm; }
          body { font-family: sans-serif; font-size: 12px; }
          .sequence { -fs-page-sequence: start; page-break-before: always; }
          .chapter + .chapter { page-break-before: always; }
          .new-page { page-break-before: always; }
          a.toc::after { content: " p" target-counter(attr(href), page); }
        </style>
        """;

    @Test
    void targetInSinglePageSequence() {
        PDF pdf = renderPdf("""
            <p><a class="toc" href="#alpha">Alpha</a></p>
            <p><a class="toc" href="#beta">Beta</a></p>
            <div class="sequence">
              <div class="chapter" id="alpha">Alpha chapter</div>
              <div class="chapter" id="beta">Beta chapter</div>
            </div>
            """);

        assertThat(pdf).containsText("Alpha p1", "Beta p2");
    }

    @Test
    void targetInLastOfSeveralPageSequences() {
        PDF pdf = renderPdf("""
            <p><a class="toc" href="#alpha">Alpha</a></p>
            <p><a class="toc" href="#beta">Beta</a></p>
            <p><a class="toc" href="#gamma">Gamma</a></p>
            <p><a class="toc" href="#delta">Delta</a></p>
            <div class="sequence">
              <div class="chapter" id="alpha">Alpha chapter</div>
              <div class="chapter" id="beta">Beta chapter</div>
            </div>
            <div class="sequence">
              <div class="chapter" id="gamma">Gamma chapter</div>
              <div class="chapter" id="delta">Delta chapter</div>
            </div>
            """);

        assertThat(pdf).containsText("Alpha p1", "Beta p2", "Gamma p1", "Delta p2");
    }

    @Test
    void targetInMiddleOfThreePageSequences() {
        PDF pdf = renderPdf("""
            <p><a class="toc" href="#beta">Beta</a></p>
            <p><a class="toc" href="#gamma">Gamma</a></p>
            <div class="sequence"><div class="chapter" id="alpha">Alpha chapter</div></div>
            <div class="sequence">
              <div class="chapter">Intro chapter</div>
              <div class="chapter" id="beta">Beta chapter</div>
            </div>
            <div class="sequence"><div class="chapter" id="gamma">Gamma chapter</div></div>
            """);

        assertThat(pdf).containsText("Beta p2", "Gamma p1");
    }

    @Test
    void targetIsThePageSequenceStart() {
        PDF pdf = renderPdf("""
            <p><a class="toc" href="#first">First</a></p>
            <p><a class="toc" href="#second">Second</a></p>
            <div class="sequence" id="first"><div class="chapter">First chapter</div></div>
            <div class="sequence" id="second"><div class="chapter">Second chapter</div></div>
            """);

        assertThat(pdf).containsText("First p1", "Second p1");
    }

    @Test
    void targetBeforeFirstPageSequence() {
        PDF pdf = renderPdf("""
            <p><a class="toc" href="#intro">Intro</a></p>
            <div class="new-page" id="intro">Intro text</div>
            <div class="sequence">Sequence text</div>
            """);

        assertThat(pdf).containsText("Intro p2");
    }

    @Test
    void targetBeforeFirstPageSequenceWithInitialPageNumber() {
        PDF pdf = renderPdf("""
            <p><a class="toc" href="#intro">Intro</a></p>
            <div class="new-page" id="intro">Intro text</div>
            <div class="sequence">Sequence text</div>
            """, 5);

        assertThat(pdf).containsText("Intro p6");
    }

    @Test
    void targetOnPageWhereNextPageSequenceStartsMidPage() {
        PDF pdf = renderPdf("""
            <p><a class="toc" href="#top">Top</a></p>
            <div class="sequence">first sequence</div>
            <div class="new-page" id="top">Top of page</div>
            <div style="-fs-page-sequence: start">second sequence starts mid-page</div>
            """);

        assertThat(pdf).containsText("Top p1");
    }

    @Test
    void targetWithoutPageSequences() {
        PDF pdf = renderPdf("""
            <p><a class="toc" href="#alpha">Alpha</a></p>
            <div class="new-page" id="alpha">Alpha text</div>
            """);

        assertThat(pdf).containsText("Alpha p2");
    }

    private static PDF renderPdf(String body) {
        return renderPdf(body, 0);
    }

    private static PDF renderPdf(String body, int initialPageNo) {
        ITextRenderer renderer = new ITextRenderer();
        renderer.setDocumentFromString("<html><head>%s</head><body>%s</body></html>".formatted(STYLE, body));
        renderer.layout();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        renderer.createPDF(out, true, initialPageNo);
        return new PDF(out.toByteArray());
    }
}
