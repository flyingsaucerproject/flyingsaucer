# Changelog

## 10.10.0 (unreleased) - see https://github.com/flyingsaucerproject/flyingsaucer/milestone/58?closed=1
* #185 distribute the remaining height of a table as browsers do if a row or cell has a percentage height, or the last row has a fixed height while others do not
  * NB! In such tables the last row does not get all the remaining height anymore. Tables without row heights, with only fixed row heights, or with rows that do not fit on the page, are laid out as before.

## 10.9.0 (unreleased) - see https://github.com/flyingsaucerproject/flyingsaucer/milestone/57?closed=1
* #322 fix: a bottom margin at the end of the document no longer adds an empty last page / by Sergey Grigoriev (#791)
  * NB! A forced page break after the last element (`page-break-after: always`) no longer adds an empty last page either, as in Chromium.
    To force a blank last page (e.g. for duplex printing), put an empty block with `page-break-before: always` at the end.
* #797 fix: NPE in `target-counter()` with `-fs-page-sequence`; it now shows the same page number as `counter(page)` on the target's page / by verhasi (#798)
* #500 fix: the disclosure marker of `<summary>` now follows expanding/collapsing of `<details>` in XHTMLPanel; `<details open="">` gets the "open" marker too
* #802 fix: a height or min-height of the root adds the pages it reaches (#813) / by Beehtrix
* #790 fix: count a space separator before a right padding in the `nowrap` fit / by Sergey Grigoriev (#792)
* #800 fix: draw list markers with their own font weight and style, no emulated bold/italic after a page ending with bold/italic text / by Christian Tverås (#801)
* fix: keep borders and background of rowspan cells in a repeated `thead` / by datb-com (#803)
* #804 fix: `NoSuchElementException` in PDF layout of an absolutely positioned table with collapsed borders at the top of a page / by Beehtrix (#806)
* Bump OpenPDF from 3.0.5 to 3.0.7

## 10.8.0 (22.11.2026) - see https://github.com/flyingsaucerproject/flyingsaucer/milestone/55?closed=1
* #449 generate barcodes on the fly for `<img data-barcode="...">` (#789)
* #763 Break a line at `<wbr>` (#764)
* #753 fix: break a line after a zero width space / by Sergey Grigoriev (#758)
* #752 fix: A line breaks where an inline element starts or ends inside a word (#754)
* #755 #767 No line break at an inline box inside a word / by Sergey Grigoriev (#768)
* #755 #767 Move a word to the next line before break-word breaks it (#770)
* #756 Keep the end of an inline box on the line of its overflowing text / by Sergey Grigoriev (#771)
* #772 fix: move a nowrap text that does not fit to the next line / by Sergey Grigoriev (#786)
* #779 fix: trim the trailing space of every wrapped line (also with `white-space: pre-line`) / by Sergey Grigoriev (#787)
* #778 fix: cover justified text with inline backgrounds and borders (#780)
* #757 speed up hyphenation of long texts; do not insert a hyphen into the text for each hyphenated line (#766) (#769)
* #757 perf: search for a slash only up to the next break / by Sergey Grigoriev (#766)
* #782 fix: NullPointerException for `<input type="text">` in XHTMLPanel / by 0z5a (#783)
* fix: apply CSS styles (height, padding) to form fields, including `<input type="password">`, in XHTMLPanel (#784)
* Bump FOP from 2.11 to 2.12
* Bump Batik from 1.19 to 1.20


## 10.7.0 (24.10.2026) - see https://github.com/flyingsaucerproject/flyingsaucer/milestone/54?closed=1
* #500 Expand/collapse <details> on click on <summary> in XHTMLPanel (#744)
* #742 fix: an empty line after a <br> in a table cell (#743)
* draw SVG images as vector graphics instead of rasterizing them (#746)
* #491 A <br> after an overflowing line no longer makes an empty line (#747)
* #272 Document -fs-dynamic-auto-width as a workaround for narrower margins after the first page
* #375 Fail fast when ITextRenderer is used without print mode (#750)
* #439 Is automatic page break possible? (#749)
* #272 Document -fs-dynamic-auto-width (#748)

## 10.6.0 (04.10.2026) - see https://github.com/flyingsaucerproject/flyingsaucer/milestone/53?closed=1
* #500 support `<details>` and `<summary>` elements: closed `<details>` shows only its summary, `<summary>` gets a disclosure marker (#740)
* fix: few bugs in the text line-breaking pipeline that caused text overflow and incorrect word-wrap behaviour / by Ilham Ferdian Rudianata (#724) (#725)
* fix: few bugs with fixed-layout tables / by Ilham Ferdian Rudianata (#702) (#726)
* fix: justified decorations ending in padding and on unspread lines
* #342 fix: justified underline width for text decorations / by Ferenc Karsany (#731) (#734) (#735)
* #728 fix: strikethrough and underline position/thickness for TrueType fonts (#737)
* #612 fix: repeat paginated table header above a row split across pages after an absolutely positioned element
* #379 fix: split rowspan table cells across pages without ArrayIndexOutOfBoundsException for multiple `<tbody>` with `page-break-inside: avoid` (#358) (#380)
* #528 fix: inconsistent glyph heights in Java2D rendering (#739)
* #612 fix: repeated table header missing above a row split across pages (#738)
* make class BreakPoint immutable (#730)

## 10.5.0 (17.08.2026) - see https://github.com/flyingsaucerproject/flyingsaucer/milestone/52?closed=1
* #700 Make PDFs generated by FlyingSaucer PDF/A-1 and PDF/A-3 ISO standards compatible (#701)
* #456 Accessibility support (#704) (#705) (#706) (#707) (#708) (#709) (#710) (#711)
* add `warmup` method in `flying-saucer-chrome-pdf` module to pre-download and verify Chrome browser (#714)
* #356 Support letter-spacing and word-spacing properties / by Kish Patel (#693)
* #697 fix: resolve percentage min/max-width on table cells against the table's width (#713)
* #695 Fix server-relative URLs against synthetic inline stylesheet URIs / by Burak Kalaycı (#698)

## 10.4.0 (16.07.2026) - see https://github.com/flyingsaucerproject/flyingsaucer/milestone/51?closed=1
* #506 feat(css): support CSS transform/transform-origin in PDF output (#689)
* fix(layout): honor box-sizing: border-box for display: table-cell / by Ilham Ferdian Rudianata (#682)
* feat(pdf): support inline <svg> elements in PDF output (#686)
* fix(svg): detect SVG content when the prolog opens with a comment (#690)
* log "unsupported features" warning under a dedicated logger name Html5Support (#687)
* #678 fix(security): harden DocumentBuilderFactory usage against XXE (#688)

## 10.3.0 (09.06.2026) - see https://github.com/flyingsaucerproject/flyingsaucer/milestone/50?closed=1
* #633 add flying-saucer-chrome-pdf module (#666)
* feat: add has pseudo class support / by Ilham Ferdian Rudianata (#658)
* feat: add columns support / by Ilham Ferdian Rudianata (#658)
* Bump OpenPDF from 3.0.4 to 3.0.5 (#670)

## 10.2.2 (20.05.2026) - see https://github.com/flyingsaucerproject/flyingsaucer/milestone/49?closed=1
* #668 fix loading of PNG images in PDF

## 10.2.1 (19.05.2026) - see https://github.com/flyingsaucerproject/flyingsaucer/milestone/48?closed=1
* support SVG images with BOM prefix / by Stanley Leong (#665)

## 10.2.0 (23.03.2026) - see https://github.com/flyingsaucerproject/flyingsaucer/milestone/47?closed=1
* #630 log a warning if some unsupported HTML5/CSS3 feature was found in input html (#654)
* #648 support SVG width/height in different units (#653)
* Bump com.github.librepdf:openpdf from 3.0.2 to 3.0.3 (#649)

## 10.1.0 (05.03.2026) - see https://github.com/flyingsaucerproject/flyingsaucer/milestone/46?closed=1
* Bump com.github.librepdf:openpdf from 3.0.1 to 3.0.2 (#644)

## 10.0.7 (27.02.2026) - see https://github.com/flyingsaucerproject/flyingsaucer/milestone/45?closed=1
* #567 Add several improvements to @font-face handling / by Alex Dupre (#639)
* #636 Fix : Incorrect border rendering when paginated tables span multiple pages / by dogbokchif (#637)
* Support Underline CSS (text-underline-position, text-underline-offset) / by Chanhyuk Lee (#642)

## 10.0.6 (24.10.2025) - see https://github.com/flyingsaucerproject/flyingsaucer/milestone/44?closed=1
* #611 fix NPE when table doesn't have "content limited border" (#615)
* Refactoring (#616)

## 10.0.5 (24.10.2025) - see https://github.com/flyingsaucerproject/flyingsaucer/milestone/43?closed=1
* #606 fix "Apply parent cell clipping to layers inside paginated tables" (#610)
* #596 fix "Incorrect background color area in table cells" (#608)
* #611 fix NPE when rendering tables (#608)

## 10.0.4 (17.10.2025) - see https://github.com/flyingsaucerproject/flyingsaucer/milestone/42?closed=1
* #596 Fix issue "The cell borders are rendered outside the table border" / by Chanhyuk Lee (#603)
* Minor refactoring of tables (#604)
* refactoring: Generate Lexer.java on every build (#601)

## 10.0.3 (21.10.2025) - see https://github.com/flyingsaucerproject/flyingsaucer/milestone/41?closed=1

* Enable PDF compression and specify PDF creator and producer / by Andreas Røsdal (#586)
* dynamically generate "pdf producer" containing actual FlyingSaucer and OpenPdf versions / by Andrei Solntsev (#588)

## 10.0.2 (19.10.2025) - see https://github.com/flyingsaucerproject/flyingsaucer/milestone/40?closed=1

* #477 Fix location of unordered list item marker for multiline items / by Harald Amon (#584)
* Refactoring / by Andrei Solntsev (#585)

## 10.0.1 (17.10.2025) - see https://github.com/flyingsaucerproject/flyingsaucer/milestone/39?closed=1

* fix: Exclude legacy XML libraries to prevent JPMS conflicts / by Andreas Røsdal (#580)
* cleanup: Remove leftover debug `System.out` write / by Tobias G (#563)
* cleanup: remove most of `System.out` usages / by Andrei Solntsev (#564)
* refactor: make `OutputDevice.drawImage()` parameter generic / by Andrei Solntsev (#576)
* refactor: don't reference subclass `NullImage` from superclass `AWTFSImage` to avoid classloading / by Andrei Solntsev (#579)
* refactor: convert setter to constructor parameter / by Andrei Solntsev (#564)
* dep: Bump SWT from 3.130.0 to 3.131.0 / by dependabot (#562)


## 10.0.0 (05.09.2025) - see https://github.com/flyingsaucerproject/flyingsaucer/milestone/35?closed=1
* Require Java 21 by Andreas Røsdal (#527)
* #554 update to OpenPDF 3.0.0 by Dennis Roppelt (#556) 

## 9.13.3 (24.08.2025) - see https://github.com/flyingsaucerproject/flyingsaucer/milestone/38?closed=1
* #550 fix image URL when it's not relative to CSS url (#558)
* load latest SWT binaries from Maven central repo (#559)

## 9.13.2 (11.08.2025) - see https://github.com/flyingsaucerproject/flyingsaucer/milestone/37?closed=1
* enable anti-aliasing by default

## 9.13.1 (17.07.2025) - see https://github.com/flyingsaucerproject/flyingsaucer/milestone/36?closed=1
* #530 fix `page-break-inside:` - thanks to xlaussel (#536)
* #537 #540 fix size of base64-encoded images (#541)
* #539 restore original design of ITextFSImage (#541)

## 9.13.0 (28.06.2025) - see https://github.com/flyingsaucerproject/flyingsaucer/milestone/34?closed=1
* Support SVG images (#523)
* support "classpath:" URLs with leading slash (#523)
* support "lower-greek" and "upper-greek" list styles (#522)
* bump log4j from 2.24.3 to 2.25.0 (#520)

## 9.12.1 (17.06.2025) - see https://github.com/flyingsaucerproject/flyingsaucer/milestone/33?closed=1
* Disable external entity access in XMLResource - thanks to Andreas Røsdal (#515)
* Adds a page to the root layer if there is none - thanks to @nicolaecismaru (#501)
* Refactoring (#503) (#516) (#517)
* Bump openpdf from 2.0.3 to 2.0.5  (#508) (#511)

## 9.12.0 (17.04.2025) - see https://github.com/flyingsaucerproject/flyingsaucer/milestone/32?closed=1
* Add support for linear gradients and opacity - thanks to Ondřej Španěl and haberbyte (#493) (#22)
* Fix border rounding issues and overlap singularities - thanks to Ondřej Španěl (#492)
* Make mockito a test scoped dependency - thanks to Pim Tegelaar (#497)
* Refactoring (#498)

## 9.11.6 (08.04.2025) - see https://github.com/flyingsaucerproject/flyingsaucer/milestone/31?closed=1
* #486 restore public method `setDocument` with `NamespaceHandler` argument (#488)
* refactoring: removed null checks & simplified code (#487)

## 9.11.5 (29.03.2025) - see https://github.com/flyingsaucerproject/flyingsaucer/milestone/30?closed=1
* #481 Inversion between right and left for the border-radius CSS property (#483) (#484)
* #482 Slightly decrease memory consumption in CSS parser

## 9.11.4 (21.02.2025) - see https://github.com/flyingsaucerproject/flyingsaucer/milestone/29?closed=1
* #471 restore method `setScaleToFit`  --  thanks to Wang Xinli (#472)

## 9.11.3 (29.01.2025) - see https://github.com/flyingsaucerproject/flyingsaucer/milestone/28?closed=1
* Add support for percent-encoded data URLs  --  thanks to Romain Moreau (#457)
* #466 restore class `ToPDF`
* bump PdfBox from 3.0.3 to 3.0.4 (#468)

## 9.11.2 (02.12.2024) - see https://github.com/flyingsaucerproject/flyingsaucer/milestone/27?closed=1
* restore class XHTMLPrintable (#451)

## 9.11.1 (22.11.2024) - see https://github.com/flyingsaucerproject/flyingsaucer/milestone/26?closed=1
* #447 Broken page headers in version 9.11.0 (#450)

## 9.11.0 (12.11.2024) - see https://github.com/flyingsaucerproject/flyingsaucer/milestone/25?closed=1
* Add support for `word-break:break-all` CSS property  --  thanks to Kyle Stephens (#438)
* #440 Fix relative background image (#441)
* Fix PDFAsImage scaling  --  thanks to JamesScrase-PortSwigger (#442)
* refactoring: remove setters and make many classes immutable (#434) (#435) (#443)
 
## 9.10.2 (29.10.2024) - see https://github.com/flyingsaucerproject/flyingsaucer/milestone/24?closed=1
* add overloaded method `addFontDirectory(... String encoding ...)`
* #431 fix interpretation of cell borders (#432)
* #429 fix NoSuchElementException in LayoutContext (#433)

## 9.10.1 (26.10.2024) - see https://github.com/flyingsaucerproject/flyingsaucer/milestone/23?closed=1
* #426 Fix pdf formatting (#428)
* #425 restore method `ITestRenderer.getWriter()` (#427)

## 9.10.0 (24.10.2024) - see https://github.com/flyingsaucerproject/flyingsaucer/milestone/22?closed=1
* #411 fix center li items with margin or padding  --  thanks to Harald Amon (#420)
* #404 Replace obsolete "jsr305" annotation library by JSpecify (#407)
* add @NullMarked, @Nullable and @CheckReturnValue annotations to many methods/classes/packages (#407) (#413) (#414)
* make multiple classes and fields final (#398) (#407) (#419) (#421)
* #409 remove many unused methods (#418) (#421) (#424)
* convert many constants to enums (#416)
* fix multiple warning reported by Google library "error-prone" (#421)
* #403 don't embed slf4j-api in flying-saucer-pdf-osgi (#410)  -  thanks to Konrad Windszus
* #412 Remove unused java sources from folders "src" and "flying-saucer-examples/nomaven" (#417)
* #409 remove unneeded module "flying-saucer-swt-examples" (#418)
* Bump org.apache.xmlgraphics:fop from 2.9 to 2.10 (#408)
* Bump commons-io:commons-io from 2.11.0 to 2.17.0

## 9.9.5 (30.09.2024) - see https://github.com/flyingsaucerproject/flyingsaucer/milestone/21?closed=1
* #392 Fix transparent background of resized base64 encoded images - thanks to @Openhelios (#393)
* dispose Graphics object after using it (#397)
* bump log4j from 2.24.0 to 2.24.1 (#399)

## 9.9.4 (20.09.2024) - see https://github.com/flyingsaucerproject/flyingsaucer/milestone/20?closed=1
* Set "Page only" as default initial view in PDF viewer (#390)
* #379 Revert "Overcoming Table Cell and Line Splitting Challenges (#358)"

## 9.9.3 (16.09.2024) - see https://github.com/flyingsaucerproject/flyingsaucer/milestone/19?closed=1
* #385 avoid using memory-mapped files for reading fonts (#388)
* #385 expose a public method `ITextFontResolver.addFont(BaseFont,...)` (#386)
* support `@page` property `size` with 3 values (e.g. "size: 40mm 20mm landscape") - thanks to @jelinj8 (#383)
* add details to all thrown exceptions  -  see commit 6aa47916
* remove unused classes Handler and DataURLConnection  -  see commit 65cd001b
* Bump org.apache.logging.log4j:log4j-core from 2.23.1 to 2.24.0 (#384)

## 9.9.2 (released 04.09.2024) - see https://github.com/flyingsaucerproject/flyingsaucer/milestone/18?closed=1
* #377 Add automatic module name to MANIFEST.MF files - thanks to @Openhelios (#378)

## 9.9.1 (released 26.08.2024) - see https://github.com/flyingsaucerproject/flyingsaucer/milestone/17?closed=1
* Modify pattern so that headings won't have an upper limitation for their level - thanks to Orosz Péter <peter.orosz@meta-inf.hu> (#359)
* #359 add tests for HTMLOutline
* remove links to iText from LICENSE
* #370 allow not-so-correct image url of form "data:image;base64,iVBORw...." (#371)
* Overcoming Table Cell and Line Splitting Challenges - thanks to Jérôme @syluna (#358)
* Bump com.github.librepdf:openpdf from 2.0.2 to 2.0.3 (#361)

## 9.9.0 (released 19.07.2024) - see https://github.com/flyingsaucerproject/flyingsaucer/milestone/16?closed=1
* #349 Moved `org.xhtmlrenderer.simple.PDFRenderer` to `org.xhtmlrenderer.pdf.PDFRenderer`  --  thanks to
  Aaron Verachtert (#350)
* #349 rename package "org.xhtmlrenderer.simple" in module "flaying-saucer-swt" (#351)
* #340 optimize CPU and memory consumption (#352) (#353)

## 9.8.0 (released 26.05.2024) - see https://github.com/flyingsaucerproject/flyingsaucer/milestone/15?closed=1
* Remove itext 5 support (#325)
* Remove libs (#324)
* disabled logging by default (#304)
* Add a test for the embedding of fonts declared in the css (#318)
* Bump slf4j from 2.0.12 to 2.0.13 (#310)

## 9.7.2 (released 10.04.2024) - see https://github.com/flyingsaucerproject/flyingsaucer/milestone/14?closed=1
* fix center image and glyph list item marker (#302)
* bump OpenPDF from 2.0.1 to 2.0.2 (#307)

## 9.7.1 (released 20.03.2024) - see https://github.com/flyingsaucerproject/flyingsaucer/milestone/13?closed=1
* #298 restore public method setDocument(Document) (#299)

## 9.7.0 (released 16.03.2024) - see https://github.com/flyingsaucerproject/flyingsaucer/milestone/12?closed=1
* #291 restore methods with `baseUrl` parameter (#292)
* Bump log4j from 2.23.0 to 2.23.1 (#287)
* [cleanup] cleanup CVS history in comments (#285)
* [cleanup] remove the old archive with ANT build scripts (#286)
* [cleanup] make few methods non-public (#286)
* [cleanup] remove a bunch of unused code (#286)
* [cleanup] remove unused classes (PermutationGenerator, Idents, XLayout, SystemPropertiesUtil, Zipper, Regress) (#286)
* [cleanup] replace "e.printStackTrace()" by a "standard" logging (#288)

## 9.6.1 (released 10.03.2024) - see https://github.com/flyingsaucerproject/flyingsaucer/milestone/11?closed=1
* #276 never consider table cells as "floated" (even if they have style "float: left" or "float:right") (#283)
* refactoring (remove unused methods, convert classes to records etc.) (#281) (#284)
* refactoring: make most of `setDocument()` methods private (#281)
* make toString method of Box elements more easily readable (#283)

## 9.6.0 (released 07.03.2024) - see https://github.com/flyingsaucerproject/flyingsaucer/milestone/10?closed=1
* Require Java 17 or later
* Bump openpdf from 1.3.40 to 2.0.1 (#274) (#278)
* simplify API for creating PDF (#277)
* Added F flag to make links pdf/a-1a conform (#280)

## 9.5.2 (released 26.02.2024) - see https://github.com/flyingsaucerproject/flyingsaucer/milestone/9?closed=1
* Bump openpdf from 1.3.39 to 1.3.40 (#269)
* Bump slf4j from 2.0.11 to 2.0.12 (#268)
* Bump log4j from 2.22.1 to 2.23.0 (#275)

## 9.5.1 (released 22.01.2024) - see https://github.com/flyingsaucerproject/flyingsaucer/milestone/8?closed=1
* Bump OpenPDF from 1.3.38 to 1.3.39 (#261)
* #260 change scope of jsr305 dependency from "provided" to "compile" (#263)

## 9.5.0 (released 21.01.2024) - see https://github.com/flyingsaucerproject/flyingsaucer/milestone/7?closed=1
* Require Java 11 or later (#257)
* Bump OpenPDF from 1.3.35 to 1.3.38 (#256) (#258)
* Bump Slf4j from 2.0.10 to 2.0.11 (#254)

## 9.4.1 (released 07.01.2024) - see https://github.com/flyingsaucerproject/flyingsaucer/milestone/6?closed=1
* Use URLStreamHandler for classpath protocol if available (#250)
* Add debug logs for font resolver (#252)
* Refactoring & cleanup (#253)

## 9.4.0 (released 30.12.2023) - see https://github.com/flyingsaucerproject/flyingsaucer/milestone/5?closed=1
* replace iText 2.x by OpenPDF (#245)  --  thanks to Andreas Rosdal for the initiative
* Added page size B5 (#246)  --  thanks to Mikhail Voronin
* add few overloaded constructors to ITextRenderer (#247)

## 9.3.2 (released 29.12.2023) - see https://github.com/flyingsaucerproject/flyingsaucer/milestone/4?closed=1
* #216 implement loading resources from classpath (#241)
* add nullability annotations (#238) (#240)
* refactoring: make fields final, rename fields, add nullability annotations etc. (#214) (#239)
* refactor exception handling & closing I/O resources (#243)
* upgrade from JUnit 3/4 to JUnit 5 (#244)
* Bump openpdf from 1.3.30 to 1.3.35
* Bump slf4j from 2.0.9 to 2.0.10
* Bump log4j from 2.20.0 to 2.22.1
* Bump bouncycastle from 1.76 to 1.77

## 9.3.1 (released 27.09.2023) - see https://github.com/flyingsaucerproject/flyingsaucer/milestone/3?closed=1
* #205 remove unneeded dependency `org.w3c:dom:2.3.0-jaxb-1.0.6`
* #206 do not expose JSR 302 as transitive dependency
* #207 Update maven plugins
* #212 Bump org.apache.xmlgraphics:fop from 2.2 to 2.9
* #211 Bump com.github.librepdf:openpdf from 1.3.11 to 1.3.30

## 9.3.0 (released 26.09.2023) - see https://github.com/flyingsaucerproject/flyingsaucer/milestone/1?closed=1
* #204 avoid loading CJK fonts by default
* Major refactoring: use Java generics everywhere - see PRs #196 ... #203 
* #195 setup GitHub Actions to build the project
* #173 Make VerifyGlyphExists compile using IntelliJ
* #173 add dependency `org.w3c:dom:2.3.0-jaxb-1.0.6`

## 9.2.2 (released 06.09.2023) - see https://github.com/flyingsaucerproject/flyingsaucer/milestone/2?closed=1
* #194 Remove profile definitions mistakenly reintroduced in merge
* #193 Whitespace clean-up repository-wide
* #192 Bump junit:junit from 4.10 to 4.13.1
* #189 Bump com.itextpdf:itextpdf from 5.3.0 to 5.5.13.3
* #188 Bump org.apache.xmlgraphics:fop from 2.1 to 2.2
* #186 update openpdf dependency to 1.3.30
* #184 Make CJKFont optional
