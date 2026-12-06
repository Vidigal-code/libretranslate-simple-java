package com.java.vidigal.code.language;

import java.util.Arrays;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Languages commonly offered by LibreTranslate, with the codes used by its API.
 * <p>
 * The languages actually available depend on the server; use
 * {@link LanguageRegistry#fetchFromApi(String)} to load the list of a specific instance.
 * </p>
 */
public enum Language {
    ENGLISH("en"),
    ALBANIAN("sq"),
    ARABIC("ar"),
    AZERBAIJANI("az"),
    BASQUE("eu"),
    BENGALI("bn"),
    BULGARIAN("bg"),
    CATALAN("ca"),
    CHINESE("zh"),
    CHINESE_SIMPLIFIED("zh-Hans"),
    CHINESE_TRADITIONAL("zh-Hant"),
    CZECH("cs"),
    DANISH("da"),
    DUTCH("nl"),
    ESPERANTO("eo"),
    ESTONIAN("et"),
    FINNISH("fi"),
    FRENCH("fr"),
    GALICIAN("gl"),
    GERMAN("de"),
    GREEK("el"),
    HEBREW("he"),
    HINDI("hi"),
    HUNGARIAN("hu"),
    INDONESIAN("id"),
    IRISH("ga"),
    ITALIAN("it"),
    JAPANESE("ja"),
    KOREAN("ko"),
    KYRGYZ("ky"),
    LATVIAN("lv"),
    LITHUANIAN("lt"),
    MALAY("ms"),
    NORWEGIAN("nb"),
    PERSIAN("fa"),
    POLISH("pl"),
    PORTUGUESE("pt"),
    PORTUGUESE_BRAZIL("pt-BR"),
    ROMANIAN("ro"),
    RUSSIAN("ru"),
    SERBIAN("sr"),
    SLOVAK("sk"),
    SLOVENIAN("sl"),
    SPANISH("es"),
    SWAHILI("sw"),
    SWEDISH("sv"),
    TAGALOG("tl"),
    THAI("th"),
    TURKISH("tr"),
    UKRAINIAN("uk"),
    URDU("ur"),
    VIETNAMESE("vi"),
    /** Lets the server detect the source language. Only valid as a source language. */
    AUTO("auto");

    private static final Map<String, Language> BY_CODE = Arrays.stream(values())
            .collect(Collectors.toUnmodifiableMap(language -> normalize(language.code), Function.identity()));

    private final String code;

    Language(String code) {
        this.code = code;
    }

    /**
     * Finds a language by its code, ignoring case.
     *
     * @param code the language code (e.g. "EN", "pt-br")
     * @return the matching language, or empty if the code is unknown, null or blank
     */
    public static Optional<Language> fromCode(String code) {
        if (code == null || code.isBlank()) {
            return Optional.empty();
        }
        return Optional.ofNullable(BY_CODE.get(normalize(code)));
    }

    static String normalize(String code) {
        return code.strip().toLowerCase(Locale.ROOT);
    }

    /**
     * Returns the code used by the LibreTranslate API.
     *
     * @return the language code
     */
    public String getCode() {
        return code;
    }

    @Override
    public String toString() {
        return code;
    }
}
