package com.java.vidigal.code.test.language;

import com.java.vidigal.code.language.Language;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.Arrays;
import java.util.Locale;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;

class LanguageTest {

    @ParameterizedTest
    @CsvSource({
            "en, ENGLISH",
            "EN, ENGLISH",
            "' fr ', FRENCH",
            "auto, AUTO",
            "AUTO, AUTO",
            "sq, ALBANIAN",
            "pt-br, PORTUGUESE_BRAZIL",
            "zh-Hant, CHINESE_TRADITIONAL"
    })
    void fromCodeShouldIgnoreCase(String code, Language expected) {
        assertEquals(Optional.of(expected), Language.fromCode(code));
    }

    @ParameterizedTest
    @EnumSource(Language.class)
    void fromCodeShouldFindEveryLanguage(Language language) {
        assertEquals(Optional.of(language), Language.fromCode(language.getCode()));
        assertEquals(Optional.of(language), Language.fromCode(language.getCode().toUpperCase(Locale.ROOT)));
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"  ", "xx", "INVALID", "123"})
    void fromCodeShouldReturnEmptyForUnknownCodes(String code) {
        assertEquals(Optional.empty(), Language.fromCode(code));
    }

    @Test
    void toStringShouldReturnTheCode() {
        assertEquals("en", Language.ENGLISH.toString());
        assertEquals("pt-BR", Language.PORTUGUESE_BRAZIL.toString());
        assertEquals("auto", Language.AUTO.getCode());
    }

    @Test
    void codesShouldBeUnique() {
        long distinctCodes = Arrays.stream(Language.values())
                .map(language -> language.getCode().toLowerCase(Locale.ROOT))
                .distinct()
                .count();

        assertEquals(Language.values().length, distinctCodes);
    }
}
