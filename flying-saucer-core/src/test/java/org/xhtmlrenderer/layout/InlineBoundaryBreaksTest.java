package org.xhtmlrenderer.layout;

import org.junit.jupiter.api.Test;
import org.xhtmlrenderer.css.style.CalculatedStyle;
import org.xhtmlrenderer.css.style.derived.BorderPropertySet;
import org.xhtmlrenderer.css.style.derived.RectPropertySet;
import org.xhtmlrenderer.render.InlineBox;

import java.util.List;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyFloat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockingDetails;
import static org.mockito.Mockito.when;

class InlineBoundaryBreaksTest {
    private final LayoutContext c = mock();
    private final CalculatedStyle style = mock();

    /** Each box finds the edge after it once: a run of empty boxes is not scanned again for each box in it. */
    @Test
    void aRunOfEmptyBoxesIsScannedOnce() {
        when(style.getBorder(any())).thenReturn(BorderPropertySet.EMPTY_BORDER);
        when(style.getPaddingRect(anyFloat(), any())).thenReturn(RectPropertySet.ALL_ZEROS);
        int count = 1_000;
        List<Styleable> content = IntStream.range(0, count).<Styleable>mapToObj(i -> emptyBox()).toList();
        InlineBoundaryBreaks breaks = new InlineBoundaryBreaks(c, content, 500);

        assertThat(IntStream.range(0, count).filter(breaks::edgeAfterText)).isEmpty();

        long borders = mockingDetails(style).getInvocations().stream()
                .filter(invocation -> invocation.getMethod().getName().equals("getBorder"))
                .count();
        assertThat(borders).isLessThan(5L * count);
    }

    private InlineBox emptyBox() {
        InlineBox box = new InlineBox("", null, null, null, null, null, style);
        box.setStartsHere(true);
        box.setEndsHere(true);
        return box;
    }
}
