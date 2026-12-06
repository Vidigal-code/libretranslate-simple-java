package com.java.vidigal.code.test.request;

import com.java.vidigal.code.builder.TranslationRequestBuilder;
import com.java.vidigal.code.request.TranslationRequest;
import com.java.vidigal.code.request.TranslationResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class TranslationRequestBuilderTest {

    private TranslationRequestBuilder builder;

    @BeforeEach
    void setUp() {
        builder = new TranslationRequestBuilder();
    }

    @Test
    void shouldBuildRequestWithSingleTextAndTargetLang() {
        TranslationRequest request = builder.addText("Hello").setTargetLang("es").build();

        assertEquals(List.of("Hello"), request.texts());
        assertEquals("es", request.targetLang());
        assertNull(request.sourceLang());
    }

    @Test
    void shouldBuildRequestWithMultipleTextsAndSourceLang() {
        TranslationRequest request = builder
                .addText("Hello")
                .addTexts(List.of("World", "!"))
                .setTargetLang("fr")
                .setSourceLang("en")
                .build();

        assertEquals(new TranslationRequest(List.of("Hello", "World", "!"), "fr", "en"), request);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = " ")
    void shouldRejectMissingText(String text) {
        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class, () -> builder.addText(text));

        assertEquals("Text cannot be null or empty", exception.getMessage());
    }

    @Test
    void shouldRejectTextLongerThanTheLimit() {
        String limit = "a".repeat(TranslationRequestBuilder.MAX_TEXT_LENGTH);
        String tooLong = limit + "a";

        builder.addText(limit);
        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class, () -> builder.addText(tooLong));

        assertEquals("Text length exceeds maximum of 10000 characters", exception.getMessage());
    }

    @Test
    void shouldRequireAtLeastOneText() {
        builder.setTargetLang("fr");

        IllegalStateException exception = assertThrows(IllegalStateException.class, builder::build);

        assertEquals("Text cannot be empty", exception.getMessage());
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = " ")
    void shouldRequireTargetLang(String targetLang) {
        builder.addText("Test").setTargetLang(targetLang);

        IllegalStateException exception = assertThrows(IllegalStateException.class, builder::build);

        assertEquals("Target language cannot be null or empty", exception.getMessage());
    }

    @Test
    void requestShouldValidateItsComponents() {
        List<String> noTexts = List.of();
        List<String> texts = List.of("Hello");

        assertThrows(IllegalArgumentException.class, () -> new TranslationRequest(noTexts, "es", null));
        assertThrows(IllegalArgumentException.class, () -> new TranslationRequest(texts, " ", null));
        assertThrows(NullPointerException.class, () -> new TranslationRequest(null, "es", null));
        assertThrows(NullPointerException.class, () -> new TranslationRequest(texts, null, null));
    }

    @Test
    void requestAndResponseShouldNotShareMutableState() {
        List<String> texts = new ArrayList<>(List.of("Hello"));
        TranslationRequest request = new TranslationRequest(texts, "es", null);

        texts.add("World");

        List<String> requestTexts = request.texts();
        assertEquals(List.of("Hello"), requestTexts);
        assertThrows(UnsupportedOperationException.class, () -> requestTexts.add("World"));
        assertThrows(NullPointerException.class, () -> new TranslationResponse(null));
    }
}
