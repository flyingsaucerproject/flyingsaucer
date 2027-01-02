package org.xhtmlrenderer.css.parser.property;

import org.junit.jupiter.api.Test;
import org.xhtmlrenderer.css.constants.CSSName;
import org.xhtmlrenderer.css.parser.CounterData;
import org.xhtmlrenderer.css.parser.PropertyValue;
import org.xhtmlrenderer.css.sheet.PropertyDeclaration;
import org.xhtmlrenderer.css.sheet.StylesheetInfo.Origin;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.w3c.dom.css.CSSPrimitiveValue.CSS_IDENT;
import static org.w3c.dom.css.CSSPrimitiveValue.CSS_NUMBER;

class CounterPropertyBuilderTest {
    private final CounterPropertyBuilder.CounterReset reset = new CounterPropertyBuilder.CounterReset();
    private final CounterPropertyBuilder.CounterIncrement increment = new CounterPropertyBuilder.CounterIncrement();
    private final CSSName counterReset = CSSName.COUNTER_RESET;
    private final CSSName counterIncrement = CSSName.COUNTER_INCREMENT;

    private static PropertyValue ident(String name) {
        return new PropertyValue(CSS_IDENT, name, name);
    }

    private static PropertyValue number(float value) {
        return new PropertyValue(CSS_NUMBER, value, Float.toString(value), null);
    }

    @SuppressWarnings("unchecked")
    private static List<CounterData> counters(List<PropertyDeclaration> declarations) {
        assertThat(declarations).hasSize(1);
        return ((PropertyValue) declarations.get(0).getValue()).getValues();
    }

    @Test
    void twoCountersWithoutValuesAreBothKept() {
        List<CounterData> result = counters(
                reset.buildDeclarations(counterReset, List.of(ident("chapter"), ident("section")), Origin.AUTHOR, false));

        assertThat(result).extracting(CounterData::getName).containsExactly("chapter", "section");
        assertThat(result).extracting(CounterData::getValue).containsExactly(0, 0);
    }

    @Test
    void leadingCounterWithoutValueFollowedByCounterWithValue() {
        List<CounterData> result = counters(
                reset.buildDeclarations(counterReset,
                        List.of(ident("chapter"), ident("section"), number(5)), Origin.AUTHOR, false));

        assertThat(result).extracting(CounterData::getName).containsExactly("chapter", "section");
        assertThat(result).extracting(CounterData::getValue).containsExactly(0, 5);
    }

    @Test
    void explicitValuesAreParsedForEachCounter() {
        List<CounterData> result = counters(
                increment.buildDeclarations(counterIncrement,
                        List.of(ident("a"), number(2), ident("b"), number(3)), Origin.AUTHOR, false));

        assertThat(result).extracting(CounterData::getName).containsExactly("a", "b");
        assertThat(result).extracting(CounterData::getValue).containsExactly(2, 3);
    }

    @Test
    void defaultIncrementValueIsOne() {
        List<CounterData> result = counters(
                increment.buildDeclarations(counterIncrement, List.of(ident("a"), ident("b")), Origin.AUTHOR, false));

        assertThat(result).extracting(CounterData::getValue).containsExactly(1, 1);
    }
}
