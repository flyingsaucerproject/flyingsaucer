/*
 * {{{ header & license
 * Copyright (c) 2006 Wisconsin Court System
 *
 * This program is free software; you can redistribute it and/or
 * modify it under the terms of the GNU Lesser General Public License
 * as published by the Free Software Foundation; either version 2.1
 * of the License, or (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU Lesser General Public License for more details.
 *
 * You should have received a copy of the GNU Lesser General Public License
 * along with this program; if not, write to the Free Software
 * Foundation, Inc., 59 Temple Place - Suite 330, Boston, MA 02111-1307, USA.
 * }}}
 */
package org.xhtmlrenderer.pdf;

import org.jspecify.annotations.Nullable;
import org.openpdf.text.DocumentException;
import org.openpdf.text.Image;
import org.openpdf.text.pdf.CMYKColor;
import org.openpdf.text.pdf.PdfAction;
import org.openpdf.text.pdf.PdfAnnotation;
import org.openpdf.text.pdf.PdfArray;
import org.openpdf.text.pdf.PdfBorderArray;
import org.openpdf.text.pdf.PdfBorderDictionary;
import org.openpdf.text.pdf.PdfContentByte;
import org.openpdf.text.pdf.PdfDestination;
import org.openpdf.text.pdf.PdfDictionary;
import org.openpdf.text.pdf.PdfGState;
import org.openpdf.text.pdf.PdfImportedPage;
import org.openpdf.text.pdf.PdfIndirectReference;
import org.openpdf.text.pdf.PdfName;
import org.openpdf.text.pdf.PdfNumber;
import org.openpdf.text.pdf.PdfOutline;
import org.openpdf.text.pdf.PdfReader;
import org.openpdf.text.pdf.PdfString;
import org.openpdf.text.pdf.PdfStructureElement;
import org.openpdf.text.pdf.PdfTemplate;
import org.openpdf.text.pdf.PdfTextArray;
import org.openpdf.text.pdf.PdfTransparencyGroup;
import org.openpdf.text.pdf.PdfWriter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.xhtmlrenderer.css.constants.CSSName;
import org.xhtmlrenderer.css.constants.IdentValue;
import org.xhtmlrenderer.css.parser.FSCMYKColor;
import org.xhtmlrenderer.css.parser.FSColor;
import org.xhtmlrenderer.css.parser.FSRGBColor;
import org.xhtmlrenderer.css.style.CalculatedStyle;
import org.xhtmlrenderer.css.style.CalculatedStyle.Edge;
import org.xhtmlrenderer.css.style.CssContext;
import org.xhtmlrenderer.css.style.derived.BorderPropertySet;
import org.xhtmlrenderer.css.style.derived.FSLinearGradient;
import org.xhtmlrenderer.css.value.FontSpecification;
import org.xhtmlrenderer.extend.FSImage;
import org.xhtmlrenderer.extend.NamespaceHandler;
import org.xhtmlrenderer.layout.SharedContext;
import org.xhtmlrenderer.newtable.TableBox;
import org.xhtmlrenderer.newtable.TableCellBox;
import org.xhtmlrenderer.newtable.TableRowBox;
import org.xhtmlrenderer.newtable.TableSectionBox;
import org.xhtmlrenderer.render.AbstractOutputDevice;
import org.xhtmlrenderer.render.BlockBox;
import org.xhtmlrenderer.render.Box;
import org.xhtmlrenderer.render.InlineLayoutBox;
import org.xhtmlrenderer.render.InlineText;
import org.xhtmlrenderer.render.JustificationInfo;
import org.xhtmlrenderer.render.PageBox;
import org.xhtmlrenderer.render.RenderingContext;
import org.xhtmlrenderer.util.Configuration;
import org.xhtmlrenderer.util.XRLog;
import org.xhtmlrenderer.util.XRRuntimeException;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.Stroke;
import java.awt.geom.AffineTransform;
import java.awt.geom.Area;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Line2D;
import java.awt.geom.NoninvertibleTransformException;
import java.awt.geom.PathIterator;
import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;
import java.io.IOException;
import java.net.URI;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Map.Entry;
import java.util.Optional;
import java.util.Set;
import java.util.logging.Level;
import java.util.regex.Pattern;

import static java.util.Collections.emptyList;
import static java.util.Comparator.comparingInt;
import static org.openpdf.text.pdf.PdfGState.BM_MULTIPLY;
import static org.openpdf.text.pdf.PdfGState.BM_NORMAL;
import static org.openpdf.text.pdf.PdfObject.TEXT_UNICODE;
import static org.xhtmlrenderer.css.constants.IdentValue.MULTIPLY;

/**
 * This class is largely based on {@link org.openpdf.text.pdf.PdfGraphics2D}.
 * See <a href="http://sourceforge.net/projects/itext/">http://sourceforge.net/
 * projects/itext/</a> for license information.
 */
public class ITextOutputDevice extends AbstractOutputDevice<FSImage, ITextFSFont> {
    private enum DrawType {
        FILL, STROKE, CLIP
    }

    private static final AffineTransform IDENTITY = new AffineTransform();

    private static final BasicStroke STROKE_ONE = new BasicStroke(1);

    private static final boolean ROUND_RECT_DIMENSIONS_DOWN = Configuration.isTrue("xr.pdf.round.rect.dimensions.down", false);
    private static final Logger log = LoggerFactory.getLogger(ITextOutputDevice.class);

    @Nullable
    private PdfContentByte _currentPage;
    private float _pageHeight;

    @Nullable
    private ITextFSFont _font;

    private AffineTransform _transform = new AffineTransform();
    private final Deque<AffineTransform> _transformStack = new ArrayDeque<>();

    private Color _color = Color.BLACK;

    @Nullable
    private Color _fillColor;
    @Nullable
    private Color _strokeColor;

    @Nullable
    private Stroke _stroke;
    @Nullable
    private Stroke _originalStroke;
    @Nullable
    private Stroke _oldStroke;

    private float _opacity = 1.0f;
    private PdfName _blendMode = BM_NORMAL;
    private boolean _blendingWarningLogged;

    @Nullable
    private Area _clip;

    @Nullable
    private SharedContext _sharedContext;
    private final float _dotsPerPoint;

    @Nullable
    private PdfWriter _writer;

    private final Map<URI, PdfReader> _readerCache = new HashMap<>();

    @Nullable
    private PdfDestination _defaultDestination;

    private List<Bookmark> _bookmarks = new ArrayList<>();

    private final List<@Nullable Metadata> _metadata = new ArrayList<>();

    @Nullable
    private Box _root;

    private int _startPageNo;

    private int _nextFormFieldIndex;

    private final Set<String> _linkTargetAreas = new HashSet<>();

    private static final Map<String, PdfName> TAGGABLE_ELEMENTS = Map.of(
            "h1", PdfName.H1,
            "h2", PdfName.H2,
            "h3", PdfName.H3,
            "h4", PdfName.H4,
            "h5", PdfName.H5,
            "h6", PdfName.H6,
            "p", PdfName.P);

    private static final Map<String, PdfName> LIST_ELEMENTS = Map.of(
            "ul", PdfName.L,
            "ol", PdfName.L,
            "li", PdfName.LI);

    // No PdfName.COLSPAN/ROWSPAN constants exist in OpenPDF; these are the raw key names the PDF/UA
    // Table attribute-owner dictionary expects (ISO 32000-2 §14.8.5.7).
    private static final PdfName COLSPAN = new PdfName("ColSpan");
    private static final PdfName ROWSPAN = new PdfName("RowSpan");

    // No PdfName.ARTIFACT constant exists in OpenPDF either.
    private static final PdfName ARTIFACT = new PdfName("Artifact");

    private final Map<Object, PdfStructureElement> _structureElements = new IdentityHashMap<>();

    // A ListItem's own text is never marked directly against the LI structure element: OpenPDF requires a
    // structure element's /K entries to be either all marked-content references or all child structure
    // elements, never a mix — and an <li> can also host a nested <ul>/<ol> (a child L element). So the
    // item's text goes under its own LBody child instead, keeping LI's kids uniformly structural.
    private final Map<Element, PdfStructureElement> _listItemBodies = new IdentityHashMap<>();

    // Same constraint as above: a table cell can hold both its own text and a real child structure
    // element (an <img>'s Figure, added directly under the cell - see beginImageStructure). Marking text
    // directly against the cell's own structure element would make its /K entries a mix of marked-content
    // references and structure elements, which OpenPDF rejects. So cell text goes under a NonStruct child
    // instead, keeping the cell's own kids uniformly structural (this wrapper, plus any Figures).
    private final Map<TableCellBox, PdfStructureElement> _tableCellTextWrappers = new IdentityHashMap<>();

    @Nullable
    private PdfStructureElement _documentStructureElement;

    public ITextOutputDevice(float dotsPerPoint) {
        _dotsPerPoint = dotsPerPoint;
    }

    public void setWriter(PdfWriter writer) {
        if (_writer != writer) {
            // Cached structure elements belong to the previous writer's PDF; carrying them over would
            // reference objects from a different document when this device is reused across createPDF calls.
            _structureElements.clear();
            _documentStructureElement = null;
            _listItemBodies.clear();
            _tableCellTextWrappers.clear();
        }
        _writer = writer;
    }

    @Nullable
    public PdfWriter getWriter() {
        return _writer;
    }

    public int getNextFormFieldIndex() {
        return ++_nextFormFieldIndex;
    }

    public void initializePage(PdfContentByte currentPage, float height) {
        _currentPage = currentPage;
        _pageHeight = height;

        _currentPage.saveState();

        _transform = new AffineTransform();
        _transform.scale(1.0d / _dotsPerPoint, 1.0d / _dotsPerPoint);

        _stroke = transformStroke(STROKE_ONE);
        _originalStroke = _stroke;
        _oldStroke = _stroke;

        setStrokeDiff(_stroke, null);

        if (_defaultDestination == null) {
            _defaultDestination = new PdfDestination(PdfDestination.FITH, height);
            _defaultDestination.addPage(_writer.getPageReference(1));
        }

        _linkTargetAreas.clear();
    }

    public void finishPage() {
        _currentPage.restoreState();
    }

    @Override
    public void paintReplacedElement(RenderingContext c, BlockBox box) {
        PdfStructureElement struct = beginImageStructure(box);
        ITextReplacedElement element = (ITextReplacedElement) box.getReplacedElement();
        element.paint(c, this, box);
        if (struct != null) {
            _currentPage.endMarkedContentSequence();
        }
    }

    @Override
    public void drawText(RenderingContext c, InlineText inlineText) {
        PdfStructureElement struct = isTagged() ? beginTextStructure(inlineText) : null;
        super.drawText(c, inlineText);
        if (struct != null) {
            _currentPage.endMarkedContentSequence();
        }
    }

    private boolean isTagged() {
        return _writer != null && _writer.isTagged();
    }

    @Nullable
    private PdfStructureElement beginTextStructure(InlineText inlineText) {
        Box box = inlineText.getParent();

        // All text anywhere inside a table cell is associated with that cell (rather than tagging a
        // <p>/<h1> nested inside it as its own child structure element), so headings/paragraphs/lists lose
        // their own tag within a cell but always correctly nest under the required Table/TR/TD hierarchy
        // instead of leaking out to the flat Document node. The text itself goes under the cell's NonStruct
        // wrapper (see tableCellTextStructureElementFor), not the cell's own structure element directly,
        // to stay homogeneous with any Figure children the cell might also have (see beginImageStructure).
        TableCellBox cell = findNearestTableCell(box);
        if (cell != null) {
            PdfStructureElement struct = tableCellTextStructureElementFor(cell);
            _currentPage.beginMarkedContentSequence(struct);
            return struct;
        }

        while (box != null) {
            Element element = box.getElement();
            if (element != null) {
                String tagName = element.getNodeName().toLowerCase(Locale.ROOT);
                PdfName flatTag = TAGGABLE_ELEMENTS.get(tagName);
                if (flatTag != null) {
                    PdfStructureElement struct = structureElementFor(element, flatTag, documentStructureElement());
                    _currentPage.beginMarkedContentSequence(struct);
                    return struct;
                }
                PdfName listTag = LIST_ELEMENTS.get(tagName);
                if (listTag != null) {
                    PdfStructureElement struct = listTag == PdfName.LI
                            ? listItemBodyStructureElementFor(element)
                            : listStructureElementFor(element, listTag);
                    _currentPage.beginMarkedContentSequence(struct);
                    return struct;
                }
                if ("a".equals(tagName) && _sharedContext.getNamespaceHandler().getLinkUri(element) != null) {
                    PdfStructureElement struct = structureElementFor(element, PdfName.LINK, documentStructureElement());
                    _currentPage.beginMarkedContentSequence(struct);
                    return struct;
                }
            }
            box = box.getParent();
        }
        return null;
    }

    @Nullable
    private static TableCellBox findNearestTableCell(@Nullable Box box) {
        while (box != null) {
            if (box instanceof TableCellBox cell) {
                return cell;
            }
            box = box.getParent();
        }
        return null;
    }

    private PdfStructureElement tableCellTextStructureElementFor(TableCellBox cell) {
        return _tableCellTextWrappers.computeIfAbsent(cell,
                c -> new PdfStructureElement(tableStructureElementFor(c), PdfName.NONSTRUCT));
    }

    private PdfStructureElement listItemBodyStructureElementFor(Element liElement) {
        return _listItemBodies.computeIfAbsent(liElement,
                e -> new PdfStructureElement(listStructureElementFor(e, PdfName.LI), PdfName.LBODY));
    }

    private PdfStructureElement listStructureElementFor(Element element, PdfName tag) {
        PdfStructureElement cached = _structureElements.get(element);
        if (cached != null) {
            return cached;
        }
        Element parentElement = nearestListAncestor(element.getParentNode());
        PdfStructureElement parent = parentElement != null
                ? listStructureElementFor(parentElement, LIST_ELEMENTS.get(parentElement.getNodeName().toLowerCase(Locale.ROOT)))
                : documentStructureElement();
        return structureElementFor(element, tag, parent);
    }

    @Nullable
    private static Element nearestListAncestor(@Nullable Node node) {
        while (node instanceof Element element) {
            if (LIST_ELEMENTS.containsKey(element.getNodeName().toLowerCase(Locale.ROOT))) {
                return element;
            }
            node = element.getParentNode();
        }
        return null;
    }

    @Nullable
    private PdfStructureElement beginImageStructure(BlockBox box) {
        if (!isTagged()) {
            return null;
        }
        Element element = box.getElement();
        if (element == null || !"img".equalsIgnoreCase(element.getNodeName())) {
            return null;
        }
        // alt="" marks the image as decorative; don't expose it to assistive technology as a Figure.
        if (element.hasAttribute("alt") && element.getAttribute("alt").isEmpty()) {
            return null;
        }
        PdfStructureElement struct = structureElementFor(element, PdfName.FIGURE, tableAncestorStructureElement(box));
        if (element.hasAttribute("alt")) {
            struct.put(PdfName.ALT, new PdfString(element.getAttribute("alt")));
        }
        _currentPage.beginMarkedContentSequence(struct);
        return struct;
    }

    private PdfStructureElement tableAncestorStructureElement(Box box) {
        Box ancestor = box.getParent();
        while (ancestor != null) {
            if (ancestor instanceof TableCellBox cell) {
                return tableStructureElementFor(cell);
            }
            ancestor = ancestor.getParent();
        }
        return documentStructureElement();
    }

    private PdfStructureElement tableStructureElementFor(BlockBox box) {
        PdfStructureElement cached = _structureElements.get(box);
        if (cached != null) {
            return cached;
        }
        Box parentBox = box.getParent();
        PdfStructureElement parent = isTableBox(parentBox) ? tableStructureElementFor((BlockBox) parentBox) : documentStructureElement();
        PdfStructureElement struct = structureElementFor(box, tableTag(box), parent);
        if (box instanceof TableCellBox cell) {
            addCellSpanAttributes(struct, cell);
        }
        return struct;
    }

    private static void addCellSpanAttributes(PdfStructureElement struct, TableCellBox cell) {
        int colSpan = cell.getStyle().getColSpan();
        int rowSpan = cell.getStyle().getRowSpan();
        if (colSpan <= 1 && rowSpan <= 1) {
            return;
        }
        PdfDictionary attributes = new PdfDictionary();
        attributes.put(PdfName.O, PdfName.TABLE);
        if (colSpan > 1) {
            attributes.put(COLSPAN, new PdfNumber(colSpan));
        }
        if (rowSpan > 1) {
            attributes.put(ROWSPAN, new PdfNumber(rowSpan));
        }
        struct.put(PdfName.A, attributes);
    }

    private static boolean isTableBox(@Nullable Box box) {
        return box instanceof TableBox || box instanceof TableSectionBox || box instanceof TableRowBox || box instanceof TableCellBox;
    }

    private static PdfName tableTag(BlockBox box) {
        if (box instanceof TableBox) {
            return PdfName.TABLE;
        }
        if (box instanceof TableSectionBox section) {
            return section.isHeader() ? PdfName.THEAD : section.isFooter() ? PdfName.TFOOT : PdfName.TBODY;
        }
        if (box instanceof TableRowBox) {
            return PdfName.TABLEROW;
        }
        if (box instanceof TableCellBox cell) {
            Element element = cell.getElement();
            return element != null && "th".equalsIgnoreCase(element.getNodeName()) ? PdfName.TH : PdfName.TD;
        }
        throw new IllegalArgumentException("Not a table box: " + box);
    }

    private PdfStructureElement structureElementFor(Object key, PdfName tag, PdfStructureElement parent) {
        return _structureElements.computeIfAbsent(key, k -> new PdfStructureElement(parent, tag));
    }

    private PdfStructureElement documentStructureElement() {
        if (_documentStructureElement == null) {
            _documentStructureElement = new PdfStructureElement(_writer.getStructureTreeRoot(), PdfName.DOCUMENT);
        }
        return _documentStructureElement;
    }

    @Override
    public void paintBackground(RenderingContext c, Box box) {
        paintAsArtifact(() -> super.paintBackground(c, box));

        processLink(c, box);
    }

    @Override
    public void paintBackground(RenderingContext c, CalculatedStyle style, Rectangle bounds, Rectangle bgImageContainer,
            BorderPropertySet border) {
        paintAsArtifact(() -> super.paintBackground(c, style, bounds, bgImageContainer, border));
    }

    @Override
    public void paintBorder(RenderingContext c, Box box) {
        paintAsArtifact(() -> super.paintBorder(c, box));
    }

    @Override
    public void paintBorder(RenderingContext c, CalculatedStyle style, Rectangle edge, int sides) {
        paintAsArtifact(() -> super.paintBorder(c, style, edge, sides));
    }

    @Override
    public void paintCollapsedBorder(RenderingContext c, BorderPropertySet border, Rectangle bounds, int side) {
        paintAsArtifact(() -> super.paintCollapsedBorder(c, border, bounds, side));
    }

    // Decorative chrome (backgrounds/borders) is marked as an Artifact rather than left untagged, so
    // assistive technology explicitly skips it instead of treating it as unmarked/ambiguous content.
    private void paintAsArtifact(Runnable painter) {
        if (isTagged()) {
            _currentPage.beginMarkedContentSequence(ARTIFACT);
            painter.run();
            _currentPage.endMarkedContentSequence();
        } else {
            painter.run();
        }
    }

    private org.openpdf.text.Rectangle calcTotalLinkArea(RenderingContext c, Box box) {
        Box current = box;
        while (true) {
            Box prev = current.getPreviousSibling();
            if (prev == null || prev.getElement() != box.getElement()) {
                break;
            }

            current = prev;
        }

        org.openpdf.text.Rectangle result = createLocalTargetArea(c, current, true);

        current = current.getNextSibling();
        while (current != null && current.getElement() == box.getElement()) {
            result = add(result, createLocalTargetArea(c, current, true));

            current = current.getNextSibling();
        }

        return result;
    }

    private org.openpdf.text.Rectangle add(org.openpdf.text.Rectangle r1, org.openpdf.text.Rectangle r2) {
        float llx = Math.min(r1.getLeft(), r2.getLeft());
        float urx = Math.max(r1.getRight(), r2.getRight());
        float lly = Math.min(r1.getBottom(), r2.getBottom());
        float ury = Math.max(r1.getTop(), r2.getTop());

        return new org.openpdf.text.Rectangle(llx, lly, urx, ury);
    }

    private String createRectKey(org.openpdf.text.Rectangle rect) {
        return rect.getLeft() + ":" + rect.getBottom() + ":" + rect.getRight() + ":" + rect.getTop();
    }

    private Optional<org.openpdf.text.Rectangle> checkLinkArea(RenderingContext c, Box box) {
        org.openpdf.text.Rectangle targetArea = calcTotalLinkArea(c, box);
        String key = createRectKey(targetArea);
        if (_linkTargetAreas.contains(key)) {
            return Optional.empty();
        }
        _linkTargetAreas.add(key);
        return Optional.of(targetArea);
    }

    private void processLink(RenderingContext c, Box box) {
        Element elem = box.getElement();
        if (elem != null) {
            NamespaceHandler handler = _sharedContext.getNamespaceHandler();
            String uri = handler.getLinkUri(elem);
            if (uri != null) {
                if (uri.length() > 1 && uri.charAt(0) == '#') {
                    String anchor = uri.substring(1);
                    Box target = _sharedContext.getBoxById(anchor);
                    if (target != null) {
                        PdfDestination dest = createDestination(c, target);

                        if (dest != null) {
                            PdfAction action = handler.getAttributeValue(elem, "onclick").isEmpty() ?
                                    gotoDestination(dest) :
                                    PdfAction.javaScript(handler.getAttributeValue(elem, "onclick"), _writer);

                            checkLinkArea(c, box).ifPresent(targetArea -> {
                                targetArea.setBorder(0);
                                targetArea.setBorderWidth(0);

                                addLinkAnnotation(action, targetArea);
                            });
                        }
                    }
                } else {
                    PdfAction action = new PdfAction(uri);
                    checkLinkArea(c, box).ifPresent(targetArea -> {
                        addLinkAnnotation(action, targetArea);
                    });
                }
            }
        }
    }

    private static PdfAction gotoDestination(PdfDestination dest) {
        PdfAction action = new PdfAction();
        action.put(PdfName.S, PdfName.GOTO);
        action.put(PdfName.D, dest);
        return action;
    }

    private void addLinkAnnotation(final PdfAction action, final org.openpdf.text.Rectangle targetArea) {
        PdfAnnotation annot = new PdfAnnotation(_writer, targetArea.getLeft(), targetArea.getBottom(),
                targetArea.getRight(), targetArea.getTop(), action);
        annot.put(PdfName.SUBTYPE, PdfName.LINK);
        annot.put(PdfName.F, new PdfNumber(PdfAnnotation.FLAGS_PRINT));

        annot.setBorderStyle(new PdfBorderDictionary(0.0f, 0));
        annot.setBorder(new PdfBorderArray(0.0f, 0.0f, 0));
        _writer.addAnnotation(annot);
    }

    public org.openpdf.text.Rectangle createLocalTargetArea(RenderingContext c, Box box) {
        return createLocalTargetArea(c, box, false);
    }

    private org.openpdf.text.Rectangle createLocalTargetArea(RenderingContext c, Box box, boolean useAggregateBounds) {
        Rectangle bounds;
        if (useAggregateBounds && box.getPaintingInfo() != null) {
            bounds = box.getPaintingInfo().getAggregateBounds();
        } else {
            bounds = box.getContentAreaEdge(box.getAbsX(), box.getAbsY(), c);
        }

        // Transform all four corners (not just one, plus untransformed width/height) so a rotated or
        // skewed transform still produces the correct axis-aligned bounding box in PDF space.
        Point2D[] docCorners = {
                new Point2D.Double(bounds.x, bounds.y),
                new Point2D.Double(bounds.x + bounds.width, bounds.y),
                new Point2D.Double(bounds.x, bounds.y + bounds.height),
                new Point2D.Double(bounds.x + bounds.width, bounds.y + bounds.height),
        };

        float minX = Float.MAX_VALUE, maxX = -Float.MAX_VALUE;
        float minY = Float.MAX_VALUE, maxY = -Float.MAX_VALUE;
        for (Point2D docCorner : docCorners) {
            Point2D pdfCorner = _transform.transform(docCorner, null);
            float x = (float) pdfCorner.getX();
            float y = normalizeY((float) pdfCorner.getY());
            minX = Math.min(minX, x);
            maxX = Math.max(maxX, x);
            minY = Math.min(minY, y);
            maxY = Math.max(maxY, y);
        }

        return new org.openpdf.text.Rectangle(minX, minY, maxX, maxY);
    }

    public org.openpdf.text.Rectangle createTargetArea(RenderingContext c, Box box) {
        PageBox current = c.getPage();
        boolean inCurrentPage = box.getAbsY() > current.getTop() && box.getAbsY() < current.getBottom();

        if (inCurrentPage || box.isContainedInMarginBox()) {
            return createLocalTargetArea(c, box);
        } else {
            Rectangle bounds = box.getContentAreaEdge(box.getAbsX(), box.getAbsY(), c);
            PageBox page = _root.getLayer().getPage(c, bounds.y);

            float bottom = getDeviceLength(page.getBottom() - (bounds.y + bounds.height)
                    + page.getMarginBorderPadding(c, Edge.BOTTOM));
            float left = getDeviceLength(page.getMarginBorderPadding(c, Edge.LEFT) + bounds.x);

            return new org.openpdf.text.Rectangle(left, bottom, left + getDeviceLength(bounds.width), bottom
                    + getDeviceLength(bounds.height));
        }
    }

    public float getDeviceLength(float length) {
        return length / _dotsPerPoint;
    }

    @Nullable
    private PdfDestination createDestination(RenderingContext c, Box box) {
        PdfDestination result = null;

        PageBox page = _root.getLayer().getPage(c, getPageRefY(box));
        if (page != null) {
            int distanceFromTop = page.getMarginBorderPadding(c, Edge.TOP);
            distanceFromTop += (int) (box.getAbsY() + box.getMargin(c).top() - page.getTop());
            result = new PdfDestination(PdfDestination.XYZ, 0, page.getHeight(c) / _dotsPerPoint - distanceFromTop / _dotsPerPoint, 0);
            result.addPage(_writer.getPageReference(_startPageNo + page.getPageNo() + 1));
        }

        return result;
    }

    @Override
    public void drawBorderLine(Shape bounds, int side, int lineWidth, boolean solid) {
       /*( float x = bounds.x;
        float y = bounds.y;
        float w = bounds.width;
        float h = bounds.height;

        float adj = solid ? (float) lineWidth / 2 : 0;
        float adj2 = lineWidth % 2 != 0 ? 0.5f : 0f;

        Line2D.Float line = null;

        // FIXME: findbugs reports possible loss of precision, compare with
        // width / (float)2
        if (side == BorderPainter.TOP) {
            line = new Line2D.Float(x + adj, y + lineWidth / 2 + adj2, x + w - adj, y + lineWidth / 2 + adj2);
        } else if (side == BorderPainter.LEFT) {
            line = new Line2D.Float(x + lineWidth / 2 + adj2, y + adj, x + lineWidth / 2 + adj2, y + h - adj);
        } else if (side == BorderPainter.RIGHT) {
            float offset = lineWidth / 2;
            if (lineWidth % 2 != 0) {
                offset += 1;
            }
            line = new Line2D.Float(x + w - offset + adj2, y + adj, x + w - offset + adj2, y + h - adj);
        } else if (side == BorderPainter.BOTTOM) {
            float offset = lineWidth / 2;
            if (lineWidth % 2 != 0) {
                offset += 1;
            }
            line = new Line2D.Float(x + adj, y + h - offset + adj2, x + w - adj, y + h - offset + adj2);
        }*/

        draw(bounds);
    }

    @Override
    public void setOpacity(float opacity) {
    	if (opacity != _opacity) {
    		PdfGState gs = new PdfGState();

        	gs.setBlendMode(BM_NORMAL);
        	gs.setFillOpacity(opacity);

        	_currentPage.setGState(gs);
        	_opacity = opacity;
    	}
	}

    @Override
    public void paintIsolated(Rectangle bounds, Runnable painter) {
        if (_writer.isPdfX()) {
            // neither transparency nor blending is allowed
            painter.run();
            return;
        }

        PdfContentByte page = _currentPage;
        Color fillColor = _fillColor;
        Color strokeColor = _strokeColor;
        Stroke oldStroke = _oldStroke;
        float opacity = _opacity;
        Area clip = _clip;

        Rectangle2D box = normalizeMatrix(_transform).createTransformedShape(bounds).getBounds2D();
        PdfTemplate group = page.createTemplate((float) box.getWidth(), (float) box.getHeight());
        group.setBoundingBox(new org.openpdf.text.Rectangle(
                (float) box.getMinX(), (float) box.getMinY(), (float) box.getMaxX(), (float) box.getMaxY()));
        group.setGroup(isolatedGroup());

        try {
            _currentPage = group;
            _fillColor = null;
            _strokeColor = null;
            _oldStroke = null;
            _opacity = 1;
            group.saveState();
            painter.run();
            group.restoreState();
        } finally {
            _currentPage = page;
            _fillColor = fillColor;
            _strokeColor = strokeColor;
            _oldStroke = oldStroke;
            _opacity = opacity;
            _clip = clip;
        }

        // Set the opacity explicitly: setClip() could have reset it
        PdfGState gs = new PdfGState();
        gs.setBlendMode(BM_NORMAL);
        gs.setFillOpacity(opacity);
        page.saveState();
        page.setGState(gs);
        page.addTemplate(group, 0, 0);
        page.restoreState();
    }

    private static PdfTransparencyGroup isolatedGroup() {
        PdfTransparencyGroup group = new PdfTransparencyGroup();
        group.setIsolated(true);
        return group;
    }

    private boolean isBlending() {
        return !BM_NORMAL.equals(_blendMode);
    }

    @Override
    public void setBlendMode(IdentValue blendMode) {
        PdfName pdfBlendMode = blendMode == MULTIPLY ? BM_MULTIPLY : BM_NORMAL;
        if (_writer.isPdfX() && !BM_NORMAL.equals(pdfBlendMode)) {
            if (!_blendingWarningLogged) {
                XRLog.render(Level.WARNING, "Ignoring background-blend-mode: blending is not supported in PDF/A and PDF/X documents");
                _blendingWarningLogged = true;
            }
            return;
        }
        if (!pdfBlendMode.equals(_blendMode)) {
            PdfGState gs = new PdfGState();
            gs.setBlendMode(pdfBlendMode);
            _currentPage.setGState(gs);
            _blendMode = pdfBlendMode;
        }
    }

    @Override
    public void setColor(FSColor color) {
        switch (color) {
            case FSRGBColor rgb ->
                _color = new Color(rgb.getRed(), rgb.getGreen(), rgb.getBlue(), (int) (rgb.getAlpha() * 255));
            case FSCMYKColor cmyk ->
                _color = new CMYKColor(cmyk.getCyan(), cmyk.getMagenta(), cmyk.getYellow(), cmyk.getBlack());
            default ->
                throw new RuntimeException("internal error: unsupported color class " + color.getClass().getName());
        }
    }

    @Override
    public void draw(Shape s) {
        followPath(s, DrawType.STROKE);
    }

    @Override
    protected void drawLine(int x1, int y1, int x2, int y2) {
        Line2D line = new Line2D.Double(x1, y1, x2, y2);
        draw(line);
    }

    @Override
    public void drawRect(int x, int y, int width, int height) {
        draw(new Rectangle(x, y, width, height));
    }

    @Override
    public void drawOval(int x, int y, int width, int height) {
        Ellipse2D oval = new Ellipse2D.Float(x, y, width, height);
        draw(oval);
    }

    @Override
    public void fill(Shape s) {
        followPath(s, DrawType.FILL);
    }

    @Override
    public void fillRect(int x, int y, int width, int height) {
        if (ROUND_RECT_DIMENSIONS_DOWN) {
            fill(new Rectangle(x, y, width - 1, height - 1));
        } else {
            fill(new Rectangle(x, y, width, height));
        }
    }

    @Override
    public void fillOval(int x, int y, int width, int height) {
        Ellipse2D oval = new Ellipse2D.Float(x, y, width, height);
        fill(oval);
    }

    @Override
    public void translate(double tx, double ty) {
        _transform.translate(tx, ty);
    }

    @Override
    public void pushTransform(RenderingContext c, Box box) {
        _transformStack.push((AffineTransform) _transform.clone());

        AffineTransform boxTransform = CssTransform.toAffineTransform(c, box);
        if (boxTransform != null) {
            _transform.concatenate(boxTransform);
        }
    }

    @Override
    public void popTransform() {
        _transform = _transformStack.pop();
    }

    @Nullable
    @Override
    public Object getRenderingHint(RenderingHints.Key key) {
        return null;
    }

    @Override
    public void setRenderingHint(RenderingHints.Key key, Object value) {
    }

    @Override
    public void setFont(ITextFSFont font) {
        _font = font;
    }

    private AffineTransform normalizeMatrix(AffineTransform current) {
        double[] mx = new double[6];
        AffineTransform result = new AffineTransform();
        result.getMatrix(mx);
        mx[3] = -1;
        mx[5] = _pageHeight;
        result = new AffineTransform(mx);
        result.concatenate(current);
        return result;
    }

    public void drawString(String s, float x, float y, @Nullable JustificationInfo info) {
        if (Configuration.isTrue("xr.renderer.replace-missing-characters", false)) {
            s = replaceMissingCharacters(s);
        }
        if (s.isEmpty())
            return;
        PdfContentByte cb = _currentPage;
        ensureFillColor();
        AffineTransform at = (AffineTransform) getTransform().clone();
        at.translate(x, y);
        AffineTransform inverse = normalizeMatrix(at);
        AffineTransform flipper = AffineTransform.getScaleInstance(1, -1);
        inverse.concatenate(flipper);
        inverse.scale(_dotsPerPoint, _dotsPerPoint);
        double[] mx = new double[6];
        inverse.getMatrix(mx);
        cb.beginText();
        // Check if bold or italic need to be emulated
        boolean resetMode = false;
        FontDescription desc = _font.getFontDescription();
        float fontSize = _font.getSize2D() / _dotsPerPoint;
        cb.setFontAndSize(desc.getFont(), fontSize);
        float b = (float) mx[1];
        float c = (float) mx[2];
        FontSpecification fontSpec = getFontSpecification();
        if (fontSpec != null) {
            int need = ITextFontResolver.convertWeightToInt(fontSpec.fontWeight());
            int have = desc.getWeight();

            if (need > have) {
                cb.setTextRenderingMode(PdfContentByte.TEXT_RENDER_MODE_FILL_STROKE);
                float lineWidth = fontSize * 0.04f; // 4% of font size
                cb.setLineWidth(lineWidth);
                resetMode = true;
                ensureStrokeColor();
            }
            if (fontSpec.fontStyle() == IdentValue.ITALIC && desc.getStyle() != IdentValue.ITALIC && desc.getStyle() != IdentValue.OBLIQUE) {
                b = 0.0f;
                c = 0.21256f;
            }
        }
        cb.setTextMatrix((float) mx[0], b, c, (float) mx[3], (float) mx[4], (float) mx[5]);
        if (info == null) {
            cb.showText(s);
        } else {
            PdfTextArray array = makeJustificationArray(s, info);
            cb.showText(array);
        }
        if (resetMode) {
            cb.setTextRenderingMode(PdfContentByte.TEXT_RENDER_MODE_FILL);
            cb.setLineWidth(1);
        }
        cb.endText();
    }

    private String replaceMissingCharacters(String string) {
        char[] charArr = string.toCharArray();
        char replacementCharacter = Configuration.valueAsChar("xr.renderer.missing-character-replacement", '#');

        // first check to see if the replacement character even exists in the
        // given font. If not, then do nothing.
        if (!_font.getFontDescription().getFont().charExists(replacementCharacter)) {
            XRLog.render(Level.INFO, "Missing replacement character [" + replacementCharacter + ":" + (int) replacementCharacter
                    + "]. No replacement will occur.");
            return string;
        }

        // iterate through each character in the string and make an appropriate
        // replacement
        for (int i = 0; i < charArr.length; i++) {
            if (!(charArr[i] == ' ' || charArr[i] == '\u00a0' || charArr[i] == '\u3000' || _font.getFontDescription().getFont()
                    .charExists(charArr[i]))) {
                XRLog.render(Level.INFO, "Missing character [" + charArr[i] + ":" + (int) charArr[i] + "] in string [" + string
                        + "]. Replacing with '" + replacementCharacter + "'");
                charArr[i] = replacementCharacter;
            }
        }

        return String.valueOf(charArr);
    }

    private PdfTextArray makeJustificationArray(String s, JustificationInfo info) {
        PdfTextArray array = new PdfTextArray();
        int len = s.length();
        for (int i = 0; i < len; ) {
            char c = s.charAt(i);
            int end = s.offsetByCodePoints(i, 1);
            array.add(s.substring(i, end));
            if (end != len) {
                float offset;
                if (c == ' ' || c == '\u00a0' || c == '\u3000') {
                    offset = info.spaceAdjust();
                } else {
                    offset = info.nonSpaceAdjust();
                }
                array.add(-offset / _dotsPerPoint * 1000 / (_font.getSize2D() / _dotsPerPoint));
            }
            i = end;
        }
        return array;
    }

    public AffineTransform getTransform() {
        return _transform;
    }

    private void ensureFillColor() {
        if (!_color.equals(_fillColor)) {
            _fillColor = _color;
            _currentPage.setColorFill(_fillColor);

            if (_fillColor.getAlpha() < 255) {
            	setOpacity(_fillColor.getAlpha()/255.0f);
            }
        }
    }

    private void ensureStrokeColor() {
        if (!_color.equals(_strokeColor)) {
            _strokeColor = _color;
            _currentPage.setColorStroke(_strokeColor);
        }
    }

    public PdfContentByte getCurrentPage() {
        return _currentPage;
    }

    private void followPath(Shape s, DrawType drawType) {
        PdfContentByte cb = _currentPage;

        if (drawType == DrawType.STROKE) {
            if (!(_stroke instanceof BasicStroke)) {
                s = _stroke.createStrokedShape(s);
                followPath(s, DrawType.FILL);
                return;
            }
        }
        if (drawType == DrawType.STROKE) {
            setStrokeDiff(_stroke, _oldStroke);
            _oldStroke = _stroke;
            ensureStrokeColor();
        } else if (drawType == DrawType.FILL) {
            ensureFillColor();
        }

        PathIterator points = drawType == DrawType.CLIP ? s.getPathIterator(IDENTITY) : s.getPathIterator(_transform);
        float[] coords = new float[6];
        int traces = 0;
        while (!points.isDone()) {
            ++traces;
            int segmentType = points.currentSegment(coords);
            normalizeY(coords);
            switch (segmentType) {
            case PathIterator.SEG_CLOSE:
                cb.closePath();
                break;

            case PathIterator.SEG_CUBICTO:
                cb.curveTo(coords[0], coords[1], coords[2], coords[3], coords[4], coords[5]);
                break;

            case PathIterator.SEG_LINETO:
                cb.lineTo(coords[0], coords[1]);
                break;

            case PathIterator.SEG_MOVETO:
                cb.moveTo(coords[0], coords[1]);
                break;

            case PathIterator.SEG_QUADTO:
                log.trace("Quad to {} {} {} {}", coords[0], coords[1], coords[2], coords[3]);
                cb.curveTo(coords[0], coords[1], coords[2], coords[3]);
                break;
            }
            points.next();
        }

        switch (drawType) {
        case FILL:
            if (traces > 0) {
                if (points.getWindingRule() == PathIterator.WIND_EVEN_ODD)
                    cb.eoFill();
                else
                    cb.fill();
            }
            break;
        case STROKE:
            if (traces > 0)
                cb.stroke();
            break;
        default: // drawType==CLIP
            if (traces == 0)
                cb.rectangle(0, 0, 0, 0);
            if (points.getWindingRule() == PathIterator.WIND_EVEN_ODD)
                cb.eoClip();
            else
                cb.clip();
            cb.newPath();
        }
    }

    private float normalizeY(float y) {
        return _pageHeight - y;
    }

    private void normalizeY(float[] coords) {
        coords[1] = normalizeY(coords[1]);
        coords[3] = normalizeY(coords[3]);
        coords[5] = normalizeY(coords[5]);
    }

    private void setStrokeDiff(Stroke newStroke, @Nullable Stroke oldStroke) {
        PdfContentByte cb = _currentPage;
        if (newStroke == oldStroke)
            return;
        if (!(newStroke instanceof BasicStroke nStroke))
            return;
        boolean oldOk = oldStroke instanceof BasicStroke;
        BasicStroke oStroke = null;
        if (oldOk)
            oStroke = (BasicStroke) oldStroke;
        if (!oldOk || nStroke.getLineWidth() != oStroke.getLineWidth())
            cb.setLineWidth(nStroke.getLineWidth());
        if (!oldOk || nStroke.getEndCap() != oStroke.getEndCap()) {
            switch (nStroke.getEndCap()) {
            case BasicStroke.CAP_BUTT:
                cb.setLineCap(0);
                break;
            case BasicStroke.CAP_SQUARE:
                cb.setLineCap(2);
                break;
            default:
                cb.setLineCap(1);
            }
        }
        if (!oldOk || nStroke.getLineJoin() != oStroke.getLineJoin()) {
            switch (nStroke.getLineJoin()) {
            case BasicStroke.JOIN_MITER:
                cb.setLineJoin(0);
                break;
            case BasicStroke.JOIN_BEVEL:
                cb.setLineJoin(2);
                break;
            default:
                cb.setLineJoin(1);
            }
        }
        if (!oldOk || nStroke.getMiterLimit() != oStroke.getMiterLimit())
            cb.setMiterLimit(nStroke.getMiterLimit());
        boolean makeDash = isMakeDash(oldOk, nStroke, oStroke);
        if (makeDash) {
            float[] dash = nStroke.getDashArray();
            if (dash == null)
                cb.setLiteral("[]0 d\n");
            else {
                cb.setLiteral('[');
                for (float v : dash) {
                    cb.setLiteral(v);
                    cb.setLiteral(' ');
                }
                cb.setLiteral(']');
                cb.setLiteral(nStroke.getDashPhase());
                cb.setLiteral(" d\n");
            }
        }
    }

    private boolean isMakeDash(boolean oldOk, BasicStroke nStroke, BasicStroke oStroke) {
        if (oldOk) {
            if (nStroke.getDashArray() != null) {
                return nStroke.getDashPhase() != oStroke.getDashPhase()
                        || !Arrays.equals(nStroke.getDashArray(), oStroke.getDashArray());
            } else {
                return oStroke.getDashArray() != null;
            }
        } else {
            return true;
        }
    }

    @Override
    public void setStroke(Stroke s) {
        _originalStroke = s;
        this._stroke = transformStroke(s);
    }

    private Stroke transformStroke(Stroke stroke) {
        if (!(stroke instanceof BasicStroke st))
            return stroke;
        float scale = (float) Math.sqrt(Math.abs(_transform.getDeterminant()));
        float[] dash = st.getDashArray();
        if (dash != null) {
            for (int k = 0; k < dash.length; ++k)
                dash[k] *= scale;
        }
        return new BasicStroke(st.getLineWidth() * scale, st.getEndCap(), st.getLineJoin(), st.getMiterLimit(), dash, st.getDashPhase()
                * scale);
    }

    @Override
    public void clip(Shape s) {
        if (s != null) {
            s = _transform.createTransformedShape(s);
            if (_clip == null)
                _clip = new Area(s);
            else
                _clip.intersect(new Area(s));
            followPath(s, DrawType.CLIP);
        } else {
            throw new XRRuntimeException("Shape is null, unexpected");
        }
    }

    @Nullable
    @Override
    public Shape getClip() {
        try {
            return _transform.createInverse().createTransformedShape(_clip);
        } catch (NoninvertibleTransformException e) {
            return null;
        }
    }

    @Override
    public void setClip(Shape s) {
        PdfContentByte cb = _currentPage;
        cb.restoreState();
        cb.saveState();
        if (s != null)
            s = _transform.createTransformedShape(s);
        if (s == null) {
            _clip = null;
        } else {
            _clip = new Area(s);
            followPath(s, DrawType.CLIP);
        }
        _fillColor = null;
        _strokeColor = null;
        _oldStroke = null;
    }

    @Override
    public Stroke getStroke() {
        return _originalStroke;
    }

    @Override
    public void drawImage(FSImage fsImage, int x, int y) {
        if (fsImage instanceof PDFAsImage pdfAsImage) {
            drawPDFAsImage(pdfAsImage, x, y);
        } else if (fsImage.getHeight() <= 0 || fsImage.getWidth() <= 0) {
            return;
        } else if (fsImage instanceof SvgImage svgImage && svgImage.isDrawableAsVector()) {
            drawSvgImage(svgImage, x, y);
        } else if (fsImage instanceof ITextFSImage iTextImage) {
            Image image = iTextImage.getImage();

            AffineTransform at = AffineTransform.getTranslateInstance(x, y);
            at.translate(0, fsImage.getHeight());
            at.scale(fsImage.getWidth(), fsImage.getHeight());

            AffineTransform inverse = normalizeMatrix(_transform);
            AffineTransform flipper = AffineTransform.getScaleInstance(1, -1);
            inverse.concatenate(at);
            inverse.concatenate(flipper);

            double[] mx = new double[6];
            inverse.getMatrix(mx);

            try {
                _currentPage.addImage(image, (float) mx[0], (float) mx[1], (float) mx[2], (float) mx[3], (float) mx[4], (float) mx[5]);
            } catch (DocumentException e) {
                throw new XRRuntimeException(e.getMessage(), e);
            }
        }
        else {
            throw new UnsupportedOperationException("Unsupported image type: " + fsImage.getClass().getName());
        }
    }

    @Override
    public void drawLinearGradient(FSLinearGradient gradient, int x, int y, int width, int height) {
    }

    private void drawSvgImage(SvgImage image, int x, int y) {
        float width = image.getWidth() / _dotsPerPoint;
        float height = image.getHeight() / _dotsPerPoint;
        PdfTemplate template = _currentPage.createTemplate(width, height);
        if (isBlending()) {
            // blend the image as a whole, not its shapes with each other
            template.setGroup(isolatedGroup());
        }
        Graphics2D g = template.createGraphicsShapes(width, height);
        try {
            g.scale(1 / _dotsPerPoint, 1 / _dotsPerPoint);
            image.draw(g);
        } finally {
            g.dispose();
        }

        AffineTransform at = AffineTransform.getTranslateInstance(x, y);
        at.translate(0, image.getHeight());
        at.scale(_dotsPerPoint, _dotsPerPoint);

        AffineTransform inverse = normalizeMatrix(_transform);
        AffineTransform flipper = AffineTransform.getScaleInstance(1, -1);
        inverse.concatenate(at);
        inverse.concatenate(flipper);

        double[] mx = new double[6];
        inverse.getMatrix(mx);
        _currentPage.addTemplate(template, (float) mx[0], (float) mx[1], (float) mx[2], (float) mx[3], (float) mx[4], (float) mx[5]);
    }

    private void drawPDFAsImage(PDFAsImage image, int x, int y) {
        // getWidth() and getHeight() are truncated to 0 for a very thin image
        if (image.getWidthAsFloat() <= 0 || image.getHeightAsFloat() <= 0) {
            return;
        }

        URI uri = image.getURI();
        PdfReader reader;

        try {
            reader = getReader(uri);
        } catch (IOException e) {
            throw new XRRuntimeException("Could not load " + uri + ": " + e.getMessage(), e);
        }

        PdfImportedPage page = getWriter().getImportedPage(reader, 1);

        // Layout uses the rotated page size, but OpenPDF imports the unrotated page.
        // Rotate clockwise about its center before scaling it into the image box.
        AffineTransform transform = normalizeMatrix(_transform);
        transform.translate(x + image.getWidthAsFloat() / 2.0, y + image.getHeightAsFloat() / 2.0);
        transform.scale(_dotsPerPoint, -_dotsPerPoint);
        transform.scale(image.scaleWidth(), image.scaleHeight());
        transform.quadrantRotate(-reader.getPageRotation(1) / 90);
        transform.translate(-page.getWidth() / 2.0, -page.getHeight() / 2.0);

        double[] mx = new double[6];
        transform.getMatrix(mx);
        PdfTemplate template = page;
        if (isBlending()) {
            // blend the page as a whole, not its shapes with each other
            template = _currentPage.createTemplate(page.getWidth(), page.getHeight());
            template.setGroup(isolatedGroup());
            template.addTemplate(page, 0, 0);
        }

        _currentPage.saveState();
        // The imported page expects the default graphics state, but should respect the current clip and blend mode
        _currentPage.setGrayFill(0);
        _currentPage.setGrayStroke(0);
        _currentPage.setLineWidth(1);
        _currentPage.setLineCap(PdfContentByte.LINE_CAP_BUTT);
        _currentPage.setLineJoin(PdfContentByte.LINE_JOIN_MITER);
        _currentPage.setMiterLimit(10);
        _currentPage.setLineDash(0);
        _currentPage.addTemplate(template, (float) mx[0], (float) mx[1], (float) mx[2], (float) mx[3], (float) mx[4], (float) mx[5]);
        _currentPage.restoreState();
    }

    public PdfReader getReader(URI uri) throws IOException {
        PdfReader result = _readerCache.get(uri);
        if (result == null) {
            result = new PdfReader(getSharedContext().getUserAgentCallback().getBinaryResource(uri.toString()));
            _readerCache.put(uri, result);
        }
        return result;
    }

    public float getDotsPerPoint() {
        return _dotsPerPoint;
    }

    public void start(Document doc) {
        loadBookmarks(doc);
        loadMetadata(doc);
    }

    public void finish(RenderingContext c, Box root) {
        writeOutline(c, root);
        writeNamedDestinations(c);
        _bookmarks.clear();
    }

    private void writeOutline(RenderingContext c, Box root) {
        if (_bookmarks.isEmpty()) {
            _bookmarks = HTMLOutline.generate(root.getElement(), root);
        }
        if (!_bookmarks.isEmpty()) {
            writeBookmarks(c, root, _writer.getRootOutline(), _bookmarks);
        }
    }

    private void writeBookmarks(RenderingContext c, Box root, PdfOutline parent, List<Bookmark> bookmarks) {
        for (Bookmark bookmark : bookmarks) {
            writeBookmark(c, root, parent, bookmark);
        }
    }

    private void writeNamedDestinations(RenderingContext c) {
        Map<String, Box> idMap = getSharedContext().getIdMap();
        if (idMap != null && !idMap.isEmpty()) {
            PdfArray destinations = new PdfArray();
            try {
                for (Entry<String, Box> entry : idMap.entrySet()) {
                    Box targetBox = entry.getValue();

                    if (targetBox.getStyle().isIdent(CSSName.FS_NAMED_DESTINATION, IdentValue.CREATE)) {
                        String anchorName = entry.getKey();
                        destinations.add(new PdfString(anchorName, TEXT_UNICODE));

                        PdfDestination dest = createDestination(c, targetBox);
                        if (dest != null) {
                            PdfIndirectReference ref = _writer.addToBody(dest).getIndirectReference();
                            destinations.add(ref);
                        }
                    }
                }

                if (!destinations.isEmpty()) {
                    PdfDictionary nameTree = new PdfDictionary();
                    nameTree.put(PdfName.NAMES, destinations);
                    PdfIndirectReference nameTreeRef = _writer.addToBody(nameTree).getIndirectReference();

                    PdfDictionary names = new PdfDictionary();
                    names.put(PdfName.DESTS, nameTreeRef);
                    PdfIndirectReference destinationsRef = _writer.addToBody(names).getIndirectReference();

                    _writer.getExtraCatalog().put(PdfName.NAMES, destinationsRef);
                }
            } catch (IOException e) {
                throw new RuntimeException(e);
            }
        }
    }

    private int getPageRefY(Box box) {
        if (box instanceof InlineLayoutBox iB) {
            return iB.getAbsY() + iB.getBaseline();
        } else {
            return box.getAbsY();
        }
    }

    private void writeBookmark(RenderingContext c, Box root, PdfOutline parent, Bookmark bookmark) {
        String href = bookmark.getHRef();
        PdfDestination target = null;
        Box box = bookmark.getBox();
        if (!href.isEmpty() && href.charAt(0) == '#') {
            box = _sharedContext.getBoxById(href.substring(1));
        }
        if (box != null) {
            PageBox page = root.getLayer().getPage(c, getPageRefY(box));
            int distanceFromTop = page.getMarginBorderPadding(c, Edge.TOP);
            distanceFromTop += box.getAbsY() - page.getTop();
            target = new PdfDestination(PdfDestination.XYZ, 0, normalizeY(distanceFromTop / _dotsPerPoint), 0);
            target.addPage(_writer.getPageReference(_startPageNo + page.getPageNo() + 1));
        }
        if (target == null) {
            target = _defaultDestination;
        }
        PdfOutline outline = new PdfOutline(parent, target, bookmark.getName());
        writeBookmarks(c, root, outline, bookmark.getChildren());
    }

    private void loadBookmarks(Document doc) {
        Element head = DOMUtil.getChild(doc.getDocumentElement(), "head");
        if (head != null) {
            Element bookmarks = DOMUtil.getChild(head, "bookmarks");
            if (bookmarks != null) {
                for (Element e : DOMUtil.getChildren(bookmarks, "bookmark")) {
                    loadBookmark(null, e);
                }
            }
        }
    }

    private void loadBookmark(Bookmark parent, Element bookmark) {
        Bookmark us = new Bookmark(bookmark.getAttribute("name"), bookmark.getAttribute("href"));
        if (parent == null) {
            _bookmarks.add(us);
        } else {
            parent.addChild(us);
        }
        for (Element e : DOMUtil.getChildren(bookmark, "bookmark")) {
            loadBookmark(us, e);
        }
    }

    static class Bookmark {
        private final String _name;
        private final String _href;
        private Box _box;

        private List<Bookmark> _children;

        Bookmark(String name, String href) {
            _name = name;
            _href = href;
        }

        public Box getBox() {
            return _box;
        }

        public void setBox(Box box) {
            _box = box;
        }

        public String getHRef() {
            return _href;
        }

        public String getName() {
            return _name;
        }

        public void addChild(Bookmark child) {
            if (_children == null) {
                _children = new ArrayList<>();
            }
            _children.add(child);
        }

        public List<Bookmark> getChildren() {
            return _children == null ? emptyList() : _children;
        }
    }

    // Metadata methods

    // Methods to load and search a document's metadata

    /**
     * Appends a name/content metadata pair to this output device. A name or
     * content value of null will be ignored.
     *
     * @param name
     *            the name of the metadata element to add.
     */
    public void addMetadata(String name, String value) {
        if (name != null && value != null) {
            Metadata m = new Metadata(name, value);
            _metadata.add(m);
        }
    }

    /**
     * Searches the metadata name/content pairs of the current document and
     * returns the content value from the first pair with a matching name. The
     * search is case-insensitive.
     *
     * @param name
     *            the metadata element name to locate.
     * @return the content value of the first found metadata element; otherwise
     *         null.
     */
    @Nullable
    public String getMetadataByName(String name) {
        for (Metadata m : _metadata) {
            if (m != null && m.getName().equalsIgnoreCase(name)) {
                return m.getContent();
            }
        }
        return null;
    }

    /**
     * Searches the metadata name/content pairs of the current document and
     * returns any content values with a matching name in an ArrayList. The
     * search is case-insensitive.
     *
     * @param name
     *            the metadata element name to locate.
     * @return an ArrayList with matching content values; otherwise an empty
     *         list.
     */
    public List<String> getMetadataListByName(String name) {
        List<String> result = new ArrayList<>();
        if (name != null) {
            for (Metadata m : _metadata) {
                if (m != null && m.getName().equalsIgnoreCase(name)) {
                    result.add(m.getContent());
                }
            }
        }
        return result;
    }

    /**
     * Locates and stores all metadata values in the document head that contain
     * name/content pairs. If there is no pair with a name of "title", any
     * content in the title element is saved as a "title" metadata item.
     *
     * @param doc
     *            the Document level node of the parsed xhtml file.
     */
    private void loadMetadata(Document doc) {
        Element head = DOMUtil.getChild(doc.getDocumentElement(), "head");
        if (head != null) {
            for (Element e : DOMUtil.getChildren(head, "meta")) {
                String name = e.getAttribute("name");
                String content = e.getAttribute("content");
                Metadata m = new Metadata(name, content);
                _metadata.add(m);
            }
            // If there is no title metadata attribute, use the document title.
            String title = getMetadataByName("title");
            if (title == null) {
                Element t = DOMUtil.getChild(head, "title");
                if (t != null) {
                    title = DOMUtil.getText(t).trim();
                    Metadata m = new Metadata("title", title);
                    _metadata.add(m);
                }
            }
        }
    }

    /**
     * Replaces all copies of the named metadata with a single value. A new
     * value of null will result in the removal of all copies of the named
     * metadata. Use {@code addMetadata} to append additional values with
     * the same name.
     *
     * @param name
     *            the metadata element name to locate.
     */
    public void setMetadata(String name, String value) {
        if (name != null) {
            boolean remove = value == null; // removing all instances of name?
            int free = -1; // first open slot in array
            for (int i = 0, len = _metadata.size(); i < len; i++) {
                Metadata m = _metadata.get(i);
                if (m != null) {
                    if (m.getName().equalsIgnoreCase(name)) {
                        if (!remove) {
                            remove = true; // remove all other instances
                            m.setContent(value);
                        } else {
                            _metadata.set(i, null);
                        }
                    }
                } else if (free == -1) {
                    free = i;
                }
            }
            if (!remove) { // not found?
                Metadata m = new Metadata(name, value);
                if (free == -1) { // no open slots?
                    _metadata.add(m);
                } else {
                    _metadata.set(free, m);
                }
            }
        }
    }

    // Class for storing metadata element name/content pairs from the head
    // section of xhtml document.
    private static final class Metadata {
        private final String _name;
        private String _content;

        private Metadata(String name, String content) {
            _name = name;
            _content = content;
        }

        String getContent() {
            return _content;
        }

        private void setContent(String content) {
            _content = content;
        }

        String getName() {
            return _name;
        }
    }

    // Metadata end

    public SharedContext getSharedContext() {
        return _sharedContext;
    }

    public void setSharedContext(SharedContext sharedContext) {
        _sharedContext = sharedContext;
        sharedContext.getCss().setSupportCMYKColors(true);
    }

    public void setRoot(Box root) {
        _root = root;
    }

    public int getStartPageNo() {
        return _startPageNo;
    }

    public void setStartPageNo(int startPageNo) {
        _startPageNo = startPageNo;
    }

    @Override
    public void drawSelection(RenderingContext c, InlineText inlineText) {
        throw new UnsupportedOperationException("Unsupported operation: drawSelection");
    }

    @Override
    public boolean isSupportsSelection() {
        return false;
    }

    @Override
    public boolean isSupportsCMYKColors() {
        return true;
    }

    public List<PagePosition> findPagePositionsByID(CssContext c, Pattern pattern) {
        Map<String, Box> idMap = _sharedContext.getIdMap();
        if (idMap == null) {
            return emptyList();
        }

        List<PagePosition> result = new ArrayList<>();
        for (Entry<String, Box> entry : idMap.entrySet()) {
            String id = entry.getKey();
            if (pattern.matcher(id).find()) {
                Box box = entry.getValue();
                PagePosition pos = calcPDFPagePosition(c, id, box);
                if (pos != null) {
                    result.add(pos);
                }
            }
        }

        result.sort(comparingInt(PagePosition::getPageNo));
        return result;
    }

    @Nullable
    private PagePosition calcPDFPagePosition(CssContext c, String id, Box box) {
        PageBox page = _root.getLayer().getLastPage(c, box);
        if (page == null) {
            return null;
        }

        float x = box.getAbsX() + page.getMarginBorderPadding(c, Edge.LEFT);
        float y = page.getBottom() - (box.getAbsY() + box.getHeight()) + page.getMarginBorderPadding(c, Edge.BOTTOM);

        return new PagePosition(id, page.getPageNo(),
                x / _dotsPerPoint, box.getEffectiveWidth() / _dotsPerPoint,
                y / _dotsPerPoint, box.getHeight() / _dotsPerPoint
        );
    }
}
