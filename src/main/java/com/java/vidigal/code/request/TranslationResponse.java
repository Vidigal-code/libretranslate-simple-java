package com.java.vidigal.code.request;

import java.util.List;
import java.util.Objects;

/**
 * The translations returned for a {@link TranslationRequest}, in the order of the requested texts.
 *
 * @param translations the translations, one per requested text
 */
public record TranslationResponse(List<Translation> translations) {

    /**
     * Takes an immutable copy of the translations.
     *
     * @throws NullPointerException if {@code translations} or one of its elements is null
     */
    public TranslationResponse {
        translations = List.copyOf(Objects.requireNonNull(translations, "translations"));
    }
}
