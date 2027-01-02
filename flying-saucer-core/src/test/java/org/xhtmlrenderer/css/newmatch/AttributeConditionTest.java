package org.xhtmlrenderer.css.newmatch;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.w3c.dom.Node;
import org.xhtmlrenderer.css.extend.AttributeResolver;
import org.xhtmlrenderer.css.extend.TreeResolver;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.xhtmlrenderer.css.newmatch.Condition.createAttributeMatchesListCondition;
import static org.xhtmlrenderer.css.newmatch.Condition.createAttributePrefixCondition;
import static org.xhtmlrenderer.css.newmatch.Condition.createAttributeSubstringCondition;
import static org.xhtmlrenderer.css.newmatch.Condition.createAttributeSuffixCondition;

class AttributeConditionTest {
    private final Node node = mock();
    private final AttributeResolver attRes = mock();
    private final TreeResolver treeRes = mock();

    @Test
    void emptyValueNeverMatchesPrefixSuffixSubstringOrListSelectors() {
        when(attRes.getAttributeValue(node, null, "data-x")).thenReturn("foo bar");

        assertThat(createAttributePrefixCondition(null, "data-x", "").matches(node, attRes, treeRes)).isFalse();
        assertThat(createAttributeSuffixCondition(null, "data-x", "").matches(node, attRes, treeRes)).isFalse();
        assertThat(createAttributeSubstringCondition(null, "data-x", "").matches(node, attRes, treeRes)).isFalse();
        assertThat(createAttributeMatchesListCondition(null, "data-x", "").matches(node, attRes, treeRes)).isFalse();

        when(attRes.getAttributeValue(node, null, "data-x")).thenReturn("");
        assertThat(createAttributePrefixCondition(null, "data-x", "").matches(node, attRes, treeRes)).isFalse();
        assertThat(createAttributeSuffixCondition(null, "data-x", "").matches(node, attRes, treeRes)).isFalse();
        assertThat(createAttributeSubstringCondition(null, "data-x", "").matches(node, attRes, treeRes)).isFalse();
        assertThat(createAttributeMatchesListCondition(null, "data-x", "").matches(node, attRes, treeRes)).isFalse();
    }

    @Test
    void listConditionMatchesAcrossCssWhitespaceWithoutMatchingWhitespaceInValue() {
        when(attRes.getAttributeValue(node, null, "data-tags")).thenReturn("alpha\tbeta\ngamma\r\ndelta\fepsilon");

        assertThat(createAttributeMatchesListCondition(null, "data-tags", "alpha").matches(node, attRes, treeRes)).isTrue();
        assertThat(createAttributeMatchesListCondition(null, "data-tags", "beta").matches(node, attRes, treeRes)).isTrue();
        assertThat(createAttributeMatchesListCondition(null, "data-tags", "gamma").matches(node, attRes, treeRes)).isTrue();
        assertThat(createAttributeMatchesListCondition(null, "data-tags", "delta").matches(node, attRes, treeRes)).isTrue();
        assertThat(createAttributeMatchesListCondition(null, "data-tags", "epsilon").matches(node, attRes, treeRes)).isTrue();

        assertThat(createAttributeMatchesListCondition(null, "data-tags", "alpha\tbeta").matches(node, attRes, treeRes)).isFalse();
        assertThat(createAttributeMatchesListCondition(null, "data-tags", "bet").matches(node, attRes, treeRes)).isFalse();
        assertThat(createAttributeMatchesListCondition(null, "data-tags", " ").matches(node, attRes, treeRes)).isFalse();
    }

    @Test
    void listConditionMatchesOrdinarySpaceSeparatedWords() {
        when(attRes.getAttributeValue(node, null, "data-tags")).thenReturn("  alpha beta  gamma ");

        assertThat(createAttributeMatchesListCondition(null, "data-tags", "alpha").matches(node, attRes, treeRes)).isTrue();
        assertThat(createAttributeMatchesListCondition(null, "data-tags", "beta").matches(node, attRes, treeRes)).isTrue();
        assertThat(createAttributeMatchesListCondition(null, "data-tags", "gamma").matches(node, attRes, treeRes)).isTrue();

        assertThat(createAttributeMatchesListCondition(null, "data-tags", "alpha beta").matches(node, attRes, treeRes)).isFalse();
        assertThat(createAttributeMatchesListCondition(null, "data-tags", "alp").matches(node, attRes, treeRes)).isFalse();
        assertThat(createAttributeMatchesListCondition(null, "data-tags", " ").matches(node, attRes, treeRes)).isFalse();
    }

    @ParameterizedTest
    @CsvSource({
        "foobar, foo, true",
        "foobar, bar, false"
    })
    void prefixConditionMatchesNonEmptyPrefix(String attrValue, String prefix, boolean expected) {
        when(attRes.getAttributeValue(node, null, "data-x")).thenReturn(attrValue);
        assertThat(createAttributePrefixCondition(null, "data-x", prefix).matches(node, attRes, treeRes))
                .isEqualTo(expected);
    }

    @ParameterizedTest
    @CsvSource({
        "foobar, bar, true",
        "foobar, foo, false"
    })
    void suffixConditionMatchesNonEmptySuffix(String attrValue, String suffix, boolean expected) {
        when(attRes.getAttributeValue(node, null, "data-x")).thenReturn(attrValue);
        assertThat(createAttributeSuffixCondition(null, "data-x", suffix).matches(node, attRes, treeRes))
                .isEqualTo(expected);
    }

    @ParameterizedTest
    @CsvSource({
        "foobar, oba, true",
        "foobar, baz, false"
    })
    void substringConditionMatchesNonEmptySubstring(String attrValue, String sub, boolean expected) {
        when(attRes.getAttributeValue(node, null, "data-x")).thenReturn(attrValue);
        assertThat(createAttributeSubstringCondition(null, "data-x", sub).matches(node, attRes, treeRes))
                .isEqualTo(expected);
    }
}
