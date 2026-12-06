package com.java.vidigal.code.test;

import com.java.vidigal.code.LibreTranslatePlugin;
import com.java.vidigal.code.client.LibreTranslateClient;
import com.java.vidigal.code.client.LibreTranslateClientImpl;
import com.java.vidigal.code.exception.LibreTranslateException;
import com.java.vidigal.code.language.LanguageRegistry;
import com.java.vidigal.code.request.Translation;
import com.java.vidigal.code.request.TranslationRequest;
import com.java.vidigal.code.request.TranslationResponse;
import com.java.vidigal.code.test.support.StubServer;
import com.java.vidigal.code.utilities.config.LibreTranslateConfig;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Tests {@link LibreTranslatePlugin} with an in-memory client.
 */
class LibreTranslatePluginTest {

    private FakeClient client;
    private LibreTranslatePlugin plugin;

    @BeforeEach
    void setUp() {
        client = new FakeClient();
        plugin = new LibreTranslatePlugin(client, new LanguageRegistry());
    }

    @Test
    void shouldTranslateSingleText() throws LibreTranslateException {
        client.respondWith("Hola");

        assertEquals("Hola", plugin.translateText("Hello", "es", "en"));
        assertEquals(new TranslationRequest(List.of("Hello"), "es", "en"), client.lastRequest());
    }

    @Test
    void shouldLetTheServerDetectTheSourceLanguage() throws LibreTranslateException {
        client.respondWith("Hola");

        assertEquals("Hola", plugin.translateText("Hello", "es"));
        assertEquals("Hola", plugin.translate("Hello", "es"));
        assertNull(client.lastRequest().sourceLang());
    }

    @Test
    void shouldSendLanguageCodesAsSpelledByTheApi() throws LibreTranslateException {
        client.respondWith("Olá");

        plugin.translateText("Hello", "PT-br", "EN");

        assertEquals("pt-BR", client.lastRequest().targetLang());
        assertEquals("en", client.lastRequest().sourceLang());
    }

    @Test
    void shouldTranslateBatch() throws LibreTranslateException {
        client.respondWith("Hola", "Mundo");

        assertEquals(List.of("Hola", "Mundo"), plugin.translateBatch(List.of("Hello", "World"), "es", "en"));
        assertEquals(List.of("Hello", "World"), client.lastRequest().texts());
    }

    @Test
    void shouldRejectUnsupportedTargetLanguage() {
        LibreTranslateException exception = assertThrows(LibreTranslateException.class,
                () -> plugin.translateText("Hello", "xx"));

        assertEquals("Unsupported target language: xx", exception.getMessage());
        assertNull(client.lastRequest(), "The API must not be called");
    }

    @Test
    void shouldRejectAutoAsTargetLanguage() {
        LibreTranslateException exception = assertThrows(LibreTranslateException.class,
                () -> plugin.translateText("Hello", "auto"));

        assertEquals("Unsupported target language: auto", exception.getMessage());
    }

    @Test
    void shouldRejectUnsupportedSourceLanguage() {
        LibreTranslateException exception = assertThrows(LibreTranslateException.class,
                () -> plugin.translateText("Hello", "es", "xx"));

        assertEquals("Unsupported source language: xx", exception.getMessage());
        assertNull(client.lastRequest(), "The API must not be called");
    }

    @Test
    void shouldAcceptLanguagesAddedToTheRegistry() throws LibreTranslateException {
        client.respondWith("Saluton");
        plugin.getLanguageRegistry().addLanguage("tlh");

        assertEquals("Saluton", plugin.translateText("Hello", "tlh"));
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = "  ")
    void shouldRejectMissingText(String text) {
        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                () -> plugin.translateText(text, "es"));

        assertEquals("Text to translate must not be null or empty", exception.getMessage());
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = "  ")
    void shouldRejectMissingTargetLanguage(String targetLang) {
        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                () -> plugin.translateText("Hello", targetLang));

        assertEquals("Target language must not be null or empty", exception.getMessage());
    }

    @ParameterizedTest
    @NullAndEmptySource
    void shouldRejectMissingBatch(List<String> texts) {
        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                () -> plugin.translateBatch(texts, "es", "en"));

        assertEquals("Text batch to translate must not be null or empty", exception.getMessage());
    }

    @Test
    void shouldRejectBatchExceedingMaxSize() {
        List<String> texts = Collections.nCopies(LibreTranslatePlugin.MAX_BATCH_SIZE + 1, "Hello");

        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                () -> plugin.translateBatch(texts, "es", "en"));

        assertEquals("Batch size exceeds maximum of 50", exception.getMessage());
    }

    @Test
    void shouldRejectBlankTextInsideBatch() {
        List<String> texts = Arrays.asList("Hello", " ");

        assertThrows(IllegalArgumentException.class, () -> plugin.translateBatch(texts, "es", "en"));
    }

    @Test
    void shouldFailWhenTranslationCountDoesNotMatch() {
        client.respondWith("Hola");
        List<String> texts = List.of("Hello", "World");

        LibreTranslateException exception = assertThrows(LibreTranslateException.class,
                () -> plugin.translateBatch(texts, "es", "en"));

        assertEquals("Invalid translation count: expected 2, got 1", exception.getMessage());
    }

    @Test
    void shouldPropagateClientFailures() {
        client.failWith(new LibreTranslateException("boom"));

        LibreTranslateException exception = assertThrows(LibreTranslateException.class,
                () -> plugin.translateText("Hello", "es"));

        assertEquals("boom", exception.getMessage());
    }

    @Test
    void shouldTranslateAsynchronously() {
        client.respondWith("Hola");
        assertEquals("Hola", plugin.translateTextAsync("Hello", "es").join());
        assertEquals("Hola", plugin.translateTextAsync("Hello", "es", "en").join());

        client.respondWith("Hola", "Mundo");
        assertEquals(List.of("Hola", "Mundo"), plugin.translateBatchAsync(List.of("Hello", "World"), "es", "en").join());
    }

    @Test
    void shouldFailAsyncTranslationForUnsupportedLanguage() {
        CompletableFuture<String> future = plugin.translateTextAsync("Hello", "xx");

        CompletionException exception = assertThrows(CompletionException.class, future::join);
        assertInstanceOf(LibreTranslateException.class, exception.getCause());
        assertEquals("Unsupported target language: xx", exception.getCause().getMessage());
    }

    @Test
    void shouldFailAsyncTranslationWhenCountDoesNotMatch() {
        client.respondWith("Hola");

        CompletableFuture<List<String>> future = plugin.translateBatchAsync(List.of("Hello", "World"), "es", "en");

        CompletionException exception = assertThrows(CompletionException.class, future::join);
        assertInstanceOf(LibreTranslateException.class, exception.getCause());
    }

    @Test
    void shouldValidateAsyncArgumentsImmediately() {
        assertThrows(IllegalArgumentException.class, () -> plugin.translateTextAsync(" ", "es"));
        assertThrows(IllegalArgumentException.class, () -> plugin.translateBatchAsync(List.of(), "es", "en"));
    }

    @Test
    void shouldCloseTheClient() {
        try (LibreTranslatePlugin closeable = new LibreTranslatePlugin(client, null)) {
            assertSame(client, closeable.getClient());
            assertNotNull(closeable.getLanguageRegistry(), "A default registry should be created");
        }
        assertEquals(1, client.closeCount);

        plugin.shutdown();
        assertEquals(2, client.closeCount);
    }

    @Test
    void shouldRejectMissingConstructorArguments() {
        LanguageRegistry registry = new LanguageRegistry();

        assertThrows(IllegalArgumentException.class, () -> new LibreTranslatePlugin((LibreTranslateConfig) null));
        assertThrows(IllegalArgumentException.class, () -> new LibreTranslatePlugin((LibreTranslateConfig) null, registry));
        assertThrows(NullPointerException.class, () -> new LibreTranslatePlugin((LibreTranslateClient) null, registry));
        assertThrows(IllegalArgumentException.class, () -> new LibreTranslatePlugin(" "));
        assertThrows(IllegalArgumentException.class, () -> new LibreTranslatePlugin("http://localhost/translate", " "));
    }

    @Test
    void shouldTranslateThroughHttp() throws Exception {
        try (StubServer server = new StubServer().enqueue(200, "{\"translatedText\":[\"Hola\"]}");
             LibreTranslatePlugin withKey = new LibreTranslatePlugin(server.translateUrl(), "secret-key");
             LibreTranslatePlugin withoutKey = new LibreTranslatePlugin(server.translateUrl())) {

            assertEquals("Hola", withKey.translateText("Hello", "es", "en"));
            assertTrue(server.lastRequest().body().contains("\"api_key\":\"secret-key\""), server.lastRequest().body());

            assertEquals("Hola", withoutKey.translateTextAsync("Hello", "es").join());
            assertInstanceOf(LibreTranslateClientImpl.class, withoutKey.getClient());
        }
    }

    /** Client that records requests and answers from memory. */
    private static final class FakeClient implements LibreTranslateClient {

        private final List<TranslationRequest> requests = new ArrayList<>();
        private TranslationResponse response = new TranslationResponse(List.of());
        private LibreTranslateException failure;
        private int closeCount;

        void respondWith(String... texts) {
            response = new TranslationResponse(Arrays.stream(texts).map(text -> new Translation(text, null)).toList());
        }

        void failWith(LibreTranslateException failure) {
            this.failure = failure;
        }

        TranslationRequest lastRequest() {
            return requests.isEmpty() ? null : requests.getLast();
        }

        @Override
        public TranslationResponse translate(TranslationRequest request) throws LibreTranslateException {
            requests.add(request);
            if (failure != null) {
                throw failure;
            }
            return response;
        }

        @Override
        public CompletableFuture<TranslationResponse> translateAsync(TranslationRequest request) {
            requests.add(request);
            return failure != null ? CompletableFuture.failedFuture(failure) : CompletableFuture.completedFuture(response);
        }

        @Override
        public void close() {
            closeCount++;
        }
    }
}
