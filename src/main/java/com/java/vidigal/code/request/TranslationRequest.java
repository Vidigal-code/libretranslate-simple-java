package com.java.vidigal.code.request;

import java.util.List;
import java.util.Objects;

/**
 * A request to translate one or more texts.
 *
 * @param texts      the texts to translate, never empty
 * @param targetLang the target language code
 * @param sourceLang the source language code, or {@code null} to let the server detect it
 */
public record TranslationRequest(List<String> texts, String targetLang, String sourceLang) {

    /**
     * Validates the request and takes an immutable copy of the texts.
     *
     * @throws NullPointerException     if {@code texts}, one of its elements or {@code targetLang} is null
     * @throws IllegalArgumentException if {@code texts} is empty or {@code targetLang} is blank
     */
    public TranslationRequest {
        texts = List.copyOf(Objects.requireNonNull(texts, "texts"));
        Objects.requireNonNull(targetLang, "targetLang");
        if (texts.isEmpty()) {
            throw new IllegalArgumentException("Texts cannot be empty");
        }
        if (targetLang.isBlank()) {
            throw new IllegalArgumentException("Target language cannot be blank");
        }
    }
}
