/*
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
 *
 */
package org.xhtmlrenderer.render;

import com.google.errorprone.annotations.CheckReturnValue;
import org.jspecify.annotations.Nullable;
import org.w3c.dom.Element;
import org.w3c.dom.Text;
import org.xhtmlrenderer.css.constants.IdentValue;
import org.xhtmlrenderer.css.extend.ContentFunction;
import org.xhtmlrenderer.css.parser.FSFunction;
import org.xhtmlrenderer.css.style.CalculatedStyle;
import org.xhtmlrenderer.css.style.CalculatedStyle.Edge;
import org.xhtmlrenderer.layout.LayoutContext;
import org.xhtmlrenderer.layout.Styleable;
import org.xhtmlrenderer.layout.TextUtil;
import org.xhtmlrenderer.layout.WhitespaceStripper;
import org.xhtmlrenderer.layout.breaker.BreakPointsProvider;
import org.xhtmlrenderer.layout.breaker.Breaker;

import java.text.BreakIterator;

import static org.xhtmlrenderer.render.Utils.appendPositioningInfo;

/**
 * A class which represents a portion of an inline element. If an inline element
 * does not contain any nested elements, then a single {@code InlineBox}
 * object will contain the content for the entire element. Otherwise, multiple
 * {@code InlineBox} objects will be created corresponding to each
 * discrete chunk of text appearing in the element. It is not rendered directly
 * (and hence does not extend from {@link Box}), but does play an important
 * role in layout (for example, when calculating min/max widths). Note that it
 * does not contain children. Inline content is stored as a flat list in the
 * layout tree. However, {@code InlineBox} does contain enough
 * information to reconstruct the original element nesting and this is, in fact,
 * done during inline layout.
 *
 * @see InlineLayoutBox
 */
public class InlineBox implements Styleable {
    @Nullable
    private Element _element;

    private String _originalText;
    private String _text;
    private boolean _removableWhitespace;
    private boolean _startsHere;
    private boolean _endsHere;

    @Nullable
    private CalculatedStyle _style;

    @Nullable
    private final ContentFunction _contentFunction;
    @Nullable
    private final FSFunction _function;

    private boolean _minMaxCalculated;
    private int _maxWidth;
    private int _minWidth;

    private int _firstLineWidth;

    private int _wordCount;
    private String _firstWord = "";
    private String _lastWord = "";
    private int _firstWordWidth;
    private int _lastWordWidth;

    @Nullable
    private final String _pseudoElementOrClass;

    @Nullable
    private final Text _textNode;

    public InlineBox(String text, @Nullable Text textNode) {
        this(text, textNode, null, null, null, null);
    }

    public InlineBox(String text, @Nullable Text textNode,
                     @Nullable ContentFunction contentFunction, @Nullable FSFunction function,
                     @Nullable Element element, @Nullable String pseudoElementOrClass) {
        this(text, textNode, contentFunction, function, element, pseudoElementOrClass, null);
    }

    public InlineBox(String text, @Nullable Text textNode,
                     @Nullable ContentFunction contentFunction, @Nullable FSFunction function,
                     @Nullable Element element, @Nullable String pseudoElementOrClass,
                     @Nullable CalculatedStyle style) {
        _text = text;
        _originalText = text;
        _textNode = textNode;
        _contentFunction = contentFunction;
        _function = function;
        _element = element;
        _pseudoElementOrClass = pseudoElementOrClass;
        _style = style;
    }

    public String getText() {
        return _text;
    }

    public void setText(String text) {
        _text = text;
        _originalText = text;
    }

    public void applyTextTransform() {
        _text = _originalText;
        _text = TextUtil.transformText(_text, getStyle());
    }

    public boolean isRemovableWhitespace() {
        return _removableWhitespace;
    }

    public void setRemovableWhitespace(boolean removableWhitespace) {
        _removableWhitespace = removableWhitespace;
    }

    public boolean isEndsHere() {
        return _endsHere;
    }

    public void setEndsHere(boolean endsHere) {
        _endsHere = endsHere;
    }

    public boolean isStartsHere() {
        return _startsHere;
    }

    public void setStartsHere(boolean startsHere) {
        _startsHere = startsHere;
    }

    @CheckReturnValue
    @Nullable
    @Override
    public CalculatedStyle getStyle() {
        return _style;
    }

    @Override
    public void setStyle(@Nullable CalculatedStyle style) {
        _style = style;
    }

    @Nullable
    @CheckReturnValue
    @Override
    public Element getElement() {
        return _element;
    }

    @Override
    public void setElement(@Nullable Element element) {
        _element = element;
    }

    @Nullable
    @CheckReturnValue
    public ContentFunction getContentFunction() {
        return _contentFunction;
    }

    public boolean isDynamicFunction() {
        return _contentFunction != null;
    }

    @CheckReturnValue
    private int getTextWidth(LayoutContext c, String s) {
        return TextUtil.textWidth(c, getStyle(), c.getFont(getStyle().getFont(c)), s);
    }

    @CheckReturnValue
    private int getMaxCharWidth(LayoutContext c, String s) {
        int result = 0;
        for (int i = 0; i < s.length(); ) {
            int codePoint = s.codePointAt(i);
            int width = getTextWidth(c, new String(Character.toChars(codePoint)));
            if (width > result) {
                result = width;
            }
            i += Character.charCount(codePoint);
        }
        return result;
    }

    private void calcMaxWidthFromLineLength(LayoutContext c, int cbWidth, boolean trim) {
        int last = 0;
        int current;

        while ( (current = _text.indexOf(WhitespaceStripper.EOL, last)) != -1) {
            String target = _text.substring(last, current);
            if (trim) {
                target = target.trim();
            }
            int length = getTextWidth(c, target);
            if (last == 0) {
                length += getStyle().getMarginBorderPadding(c, cbWidth, Edge.LEFT);
            }
            if (length > _maxWidth) {
                _maxWidth = length;
            }
            if (last == 0) {
                _firstLineWidth = length;
            }
            last = current + 1;
        }

        String target = _text.substring(last);
        if (trim) {
            target = target.trim();
        }
        int length = getTextWidth(c, target);
        length += getStyle().getMarginBorderPadding(c, cbWidth, Edge.RIGHT);
        if (length > _maxWidth) {
            _maxWidth = length;
        }
        if (last == 0) {
            _firstLineWidth = length;
        }
    }

    @CheckReturnValue
    public int getSpaceWidth(LayoutContext c) {
        return TextUtil.textWidth(c, getStyle(), getStyle().getFSFont(c), WhitespaceStripper.SPACE);
    }

    @CheckReturnValue
    public int getTrailingSpaceWidth(LayoutContext c) {
        if (!_text.isEmpty() && _text.charAt(_text.length()-1) == ' ') {
            return getSpaceWidth(c);
        } else {
            return 0;
        }
    }

    private int calcMinWidthFromWordLength(
            LayoutContext c, int cbWidth, boolean trimLeadingSpace, boolean includeWS) {
        int spaceWidth = getSpaceWidth(c);

        int last = 0;
        int current;
        int maxWidth = 0;
        int spaceCount = 0;

        boolean haveFirstWord = false;
        int firstWord = 0;
        int lastWord = 0;

        String text = getText(trimLeadingSpace);

        BreakPointsProvider breakIterator = Breaker.getBreakPointsProvider(text, c, getElement(), getStyle());

        // Breaker should be used
        while ( (current = breakIterator.next().position()) != BreakIterator.DONE) {
            String currentWord = text.substring(last, current);
            int wordWidth = getTextWidth(c, currentWord);
            int minWordWidth;
            if (getStyle().getWordWrap() == IdentValue.BREAK_WORD) {
                minWordWidth = getMaxCharWidth(c, currentWord);
            } else {
                minWordWidth = wordWidth;
            }

            if (spaceCount > 0) {
                if (includeWS) {
                    for (int i = 0; i < spaceCount; i++) {
                        wordWidth += spaceWidth;
                        minWordWidth += spaceWidth;
                    }
                } else {
                    maxWidth += spaceWidth;
                }
                spaceCount = 0;
            }
            if (minWordWidth > 0) {
                if (! haveFirstWord) {
                    firstWord = minWordWidth;
                    haveFirstWord = true;
                }
                lastWord = minWordWidth;
            }

            adjustMinWidth(minWordWidth);
            maxWidth += wordWidth;
            addWord(currentWord, wordWidth);

            last = current;
            for (int i = current; i < text.length(); i++) {
                if (text.charAt(i) == ' ') {
                    spaceCount++;
                    last++;
                } else {
                    break;
                }
            }
        }

        String currentWord = text.substring(last);
        int wordWidth = getTextWidth(c, currentWord);
        int minWordWidth;
        if (getStyle().getWordWrap() == IdentValue.BREAK_WORD) {
            minWordWidth = getMaxCharWidth(c, currentWord);
        } else {
            minWordWidth = wordWidth;
        }
        if (spaceCount > 0) {
            if (includeWS) {
                for (int i = 0; i < spaceCount; i++) {
                    wordWidth += spaceWidth;
                    minWordWidth += spaceWidth;
                }
            } else {
                maxWidth += spaceWidth;
            }
        }
        if (minWordWidth > 0) {
            if (! haveFirstWord) {
                firstWord = minWordWidth;
            }
            lastWord = minWordWidth;
        }
        adjustMinWidth(minWordWidth);
        maxWidth += wordWidth;
        addWord(currentWord, wordWidth);

        if (isStartsHere()) {
            int leftMBP = getStyle().getMarginBorderPadding(c, cbWidth, Edge.LEFT);
            adjustMinWidth(firstWord + leftMBP);
            maxWidth += leftMBP;
            _firstWordWidth += leftMBP;
            if (_wordCount == 1) {
                _lastWordWidth += leftMBP;
            }
        }

        if (isEndsHere()) {
            int rightMBP = getStyle().getMarginBorderPadding(c, cbWidth, Edge.RIGHT);
            adjustMinWidth(lastWord + rightMBP);
            maxWidth += rightMBP;
            _lastWordWidth += rightMBP;
            if (_wordCount == 1) {
                _firstWordWidth += rightMBP;
            }
        }

        return maxWidth;
    }

    private void addWord(String word, int width) {
        if (word.isEmpty()) {
            return;
        }
        if (_wordCount == 0) {
            _firstWord = word;
            _firstWordWidth = width;
        }
        _lastWord = word;
        _lastWordWidth = width;
        _wordCount++;
    }

    private void adjustMinWidth(int minWordWidth) {
        if (minWordWidth > _minWidth) {
            _minWidth = minWordWidth;
        }
    }

    @CheckReturnValue
    private String getText(boolean trimLeadingSpace) {
        if (! trimLeadingSpace) {
            return getText();
        } else {
            if (!_text.isEmpty() && _text.charAt(0) == ' ') {
                return _text.substring(1);
            } else {
                return _text;
            }
        }
    }

    @CheckReturnValue
    private int getInlineMBP(LayoutContext c, int cbWidth) {
        return getStyle().getMarginBorderPadding(c, cbWidth, Edge.LEFT) +
            getStyle().getMarginBorderPadding(c, cbWidth, Edge.RIGHT);
    }

    int nowrapTrailingSpaceWidth(LayoutContext c, boolean trimLeadingSpace) {
        String text = getText(trimLeadingSpace);
        if (!text.endsWith(" ")) {
            return 0;
        }
        // A rounded text width minus a rounded space can differ from the width of the trimmed text.
        return getTextWidth(c, text) - getTextWidth(c, text.substring(0, text.length() - 1));
    }

    /** The part of the nowrap run in this box, counting each inline edge only where it occurs. */
    int nowrapWidth(LayoutContext c, int cbWidth) {
        int left = isStartsHere() ? 0 : getStyle().getMarginBorderPadding(c, cbWidth, Edge.LEFT);
        int right = isEndsHere() ? 0 : getStyle().getMarginBorderPadding(c, cbWidth, Edge.RIGHT);
        return _minWidth - left - right;
    }

    public void calcMinMaxWidth(LayoutContext c, int cbWidth, boolean trimLeadingSpace) {
        if (! _minMaxCalculated) {
            IdentValue whitespace = getStyle().getWhitespace();
            if (whitespace == IdentValue.NOWRAP) {
                _minWidth = _maxWidth = getInlineMBP(c, cbWidth) + getTextWidth(c, getText(trimLeadingSpace));
            } else if (whitespace == IdentValue.PRE) {
                calcMaxWidthFromLineLength(c, cbWidth, false);
                _minWidth = _maxWidth;
            } else if (whitespace == IdentValue.PRE_WRAP) {
                calcMinWidthFromWordLength(c, cbWidth, false, true);
                calcMaxWidthFromLineLength(c, cbWidth, false);
            } else if (whitespace == IdentValue.PRE_LINE) {
                calcMinWidthFromWordLength(c, cbWidth, trimLeadingSpace, false);
                calcMaxWidthFromLineLength(c, cbWidth, true);
            } else /* if (whitespace == IdentValue.NORMAL) */ {
                _maxWidth = calcMinWidthFromWordLength(c, cbWidth, trimLeadingSpace, false);
            }
            _minWidth = Math.min(_maxWidth, _minWidth);
            _minMaxCalculated = true;
        }
    }

    public int getMaxWidth() {
        return _maxWidth;
    }

    public int getMinWidth() {
        return _minWidth;
    }

    public int getFirstLineWidth() {
        return _firstLineWidth;
    }

    /**
     * Whether the text has a word, measured by {@link #calcMinMaxWidth} with {@code white-space: normal} or
     * {@code pre-line}: a text between two soft wrap opportunities, including the white space before the second one.
     */
    public boolean hasWords() {
        return _wordCount > 0;
    }

    /** Whether the line may break inside the text, which then has more than one word. */
    public boolean breaksInside() {
        return _wordCount > 1;
    }

    /** The text up to the first soft wrap opportunity inside it, or the whole text if there is none. */
    public String firstWord() {
        return _firstWord;
    }

    /** The text after the last soft wrap opportunity inside it, or the whole text if there is none. */
    public String lastWord() {
        return _lastWord;
    }

    /**
     * The width of {@link #firstWord()}, with the margin, border and padding at the start of the element if it starts
     * here, and, if the line does not break inside the text, those at the end of the element if it ends here.
     */
    public int firstWordWidth() {
        return _firstWordWidth;
    }

    /**
     * The width of {@link #lastWord()}, with the margin, border and padding at the end of the element if it ends here,
     * and, if the line does not break inside the text, those at the start of the element if it starts here.
     */
    public int lastWordWidth() {
        return _lastWordWidth;
    }

    @Nullable
    @CheckReturnValue
    @Override
    public String getPseudoElementOrClass() {
        return _pseudoElementOrClass;
    }

    @Override
    public String toString() {
        StringBuilder result = new StringBuilder();
        result.append("InlineBox: ");
        if (getElement() != null) {
            result.append("<");
            result.append(getElement().getNodeName());
            result.append("> ");
        } else {
            result.append("(anonymous) ");
        }
        if (getPseudoElementOrClass() != null) {
            result.append(':');
            result.append(getPseudoElementOrClass());
            result.append(' ');
        }
        if (isStartsHere() || isEndsHere()) {
            result.append("(");
            if (isStartsHere()) {
                result.append("S");
            }
            if (isEndsHere()) {
                result.append("E");
            }
            result.append(") ");
        }

        appendPositioningInfo(getStyle(), result);

        result.append("(");
        result.append(shortText());
        result.append(") ");
        return result.toString();
    }

    private String shortText() {
        if (_text == null) {
            return null;
        } else {
            StringBuilder result = new StringBuilder();
            for (int i = 0; i < _text.length() && i < 40; i++) {
                char c = _text.charAt(i);
                if (c == '\n') {
                    result.append(' ');
                } else {
                    result.append(c);
                }
            }
            if (result.length() == 40) {
                result.append("...");
            }
            return result.toString();
        }
    }

    @Nullable
    public FSFunction getFunction() {
        return _function;
    }

    public void truncateText() {
        _text = "";
        _originalText = "";
    }

    @Nullable
    @CheckReturnValue
    public Text getTextNode() {
        return _textNode;
    }
}
