package org.xhtmlrenderer.css.newmatch;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.xhtmlrenderer.css.newmatch.Condition.LangCondition;

import static org.assertj.core.api.Assertions.assertThat;
import static org.xhtmlrenderer.css.newmatch.Condition.createLangCondition;

class LangConditionTest {
    private final LangCondition condition = (LangCondition) createLangCondition("et");

    @ParameterizedTest
    @CsvSource({
        "zh-Hant, true",
        "zh-Hant-TW, true",
        "ZH-hant-tw, true",
        "zh, false",
        "zh-Hantx, false",
        "zh-TW, false"
    })
    void matchesHyphenatedLanguage(String lang, boolean expected) {
        LangCondition language = (LangCondition) createLangCondition("zh-Hant");
        assertThat(language.matches(lang)).isEqualTo(expected);
    }

    @Test
    void langAttributeEqualsExpectedLanguage() {
        assertThat(condition.matches("et")).isTrue();
    }

    @Test
    void countryPartIsIgnored() {
        assertThat(condition.matches("et-EE")).isTrue();
        assertThat(condition.matches("et-FI")).isTrue();
    }

    @Test
    void langIsCaseInsensitive() {
        assertThat(condition.matches("ET-EE")).isTrue();
        assertThat(condition.matches("ET-EE")).isTrue();
    }

    @Test
    void langAttributeNotEqualToExpectedLanguage() {
        assertThat(condition.matches("en")).isFalse();
        assertThat(condition.matches("en-ET")).isFalse();
    }
}
