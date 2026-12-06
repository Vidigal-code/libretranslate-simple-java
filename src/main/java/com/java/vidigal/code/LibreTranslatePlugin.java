package com.java.vidigal.code;

import com.java.vidigal.code.builder.TranslationRequestBuilder;
import com.java.vidigal.code.client.LibreTranslateClient;
import com.java.vidigal.code.client.LibreTranslateClientImpl;
import com.java.vidigal.code.exception.LibreTranslateException;
import com.java.vidigal.code.language.Language;
import com.java.vidigal.code.language.LanguageRegistry;
import com.java.vidigal.code.request.Translation;
import com.java.vidigal.code.request.TranslationRequest;
import com.java.vidigal.code.request.TranslationResponse;
import com.java.vidigal.code.utilities.config.LibreTranslateConfig;

import java.util.List;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;

/**
 * Facade of the library: translates single texts or batches, synchronously or asynchronously,
 * validating the languages against a {@link LanguageRegistry} before calling the API.
 * <pre>{@code
 * try (LibreTranslatePlugin plugin = new LibreTranslatePlugin("https://libretranslate.com/translate", "your-api-key")) {
 *     String translated = plugin.translateText("Bonjour", "en", "fr");
 *     System.out.println(translated); // Hello
 * }
 * }</pre>
 *
 * @author Vidigal
 */
public class LibreTranslatePlugin implements AutoCloseable {

    /** Maximum number of texts accepted in a single batch. */
    public static final int MAX_BATCH_SIZE = 50;

    private final LibreTranslateClient client;
    private final LanguageRegistry languageRegistry;

    /**
     * Creates a plugin for a server that does not require an API key.
     *
     * @param apiUrl the URL of the translate endpoint (e.g. {@code https://libretranslate.com/translate})
     * @throws IllegalArgumentException if {@code apiUrl} is null, blank or not an HTTP(S) URL
     */
    public LibreTranslatePlugin(String apiUrl) {
        this(LibreTranslateConfig.builder().apiUrl(apiUrl).build());
    }

    /**
     * Creates a plugin with the given endpoint and API key.
     *
     * @param apiUrl the URL of the translate endpoint (e.g. {@code https://libretranslate.com/translate})
     * @param apiKey the API key sent with every request
     * @throws IllegalArgumentException if {@code apiUrl} or {@code apiKey} is null or blank
     */
    public LibreTranslatePlugin(String apiUrl, String apiKey) {
        this(LibreTranslateConfig.builder().apiUrl(apiUrl).apiKey(apiKey).build());
    }

    /**
     * Creates a plugin with a custom configuration and the default languages.
     *
     * @param config the client configuration
     * @throws IllegalArgumentException if {@code config} is null
     */
    public LibreTranslatePlugin(LibreTranslateConfig config) {
        this(config, null);
    }

    /**
     * Creates a plugin with a custom configuration and language registry.
     *
     * @param config           the client configuration
     * @param languageRegistry the registry used to validate languages, or {@code null} for the default one
     * @throws IllegalArgumentException if {@code config} is null
     */
    public LibreTranslatePlugin(LibreTranslateConfig config, LanguageRegistry languageRegistry) {
        this(new LibreTranslateClientImpl(config), languageRegistry);
    }

    /**
     * Creates a plugin on top of an existing client.
     *
     * @param client           the client used to call the API; it is closed together with the plugin
     * @param languageRegistry the registry used to validate languages, or {@code null} for the default one
     * @throws NullPointerException if {@code client} is null
     */
    public LibreTranslatePlugin(LibreTranslateClient client, LanguageRegistry languageRegistry) {
        this.client = Objects.requireNonNull(client, "client");
        this.languageRegistry = languageRegistry != null ? languageRegistry : new LanguageRegistry();
    }

    /**
     * Translates a text, letting the server detect the source language.
     *
     * @param text       the text to translate
     * @param targetLang the target language code (e.g. "en", "fr")
     * @return the translated text
     * @throws LibreTranslateException  if the translation fails or the target language is unsupported
     * @throws IllegalArgumentException if {@code text} or {@code targetLang} is null or blank
     */
    public String translate(String text, String targetLang) throws LibreTranslateException {
        return translateText(text, targetLang, null);
    }

    /**
     * Translates a text, letting the server detect the source language.
     *
     * @param text       the text to translate
     * @param targetLang the target language code (e.g. "en", "fr")
     * @return the translated text
     * @throws LibreTranslateException  if the translation fails or the target language is unsupported
     * @throws IllegalArgumentException if {@code text} or {@code targetLang} is null or blank
     */
    public String translateText(String text, String targetLang) throws LibreTranslateException {
        return translateText(text, targetLang, null);
    }

    /**
     * Translates a text.
     *
     * @param text       the text to translate
     * @param targetLang the target language code (e.g. "en", "fr")
     * @param sourceLang the source language code, or {@code null} to let the server detect it
     * @return the translated text
     * @throws LibreTranslateException  if the translation fails or a language is unsupported
     * @throws IllegalArgumentException if {@code text} or {@code targetLang} is null or blank
     */
    public String translateText(String text, String targetLang, String sourceLang) throws LibreTranslateException {
        return translateAll(singleText(text), targetLang, sourceLang).getFirst();
    }

    /**
     * Translates several texts in a single API call.
     *
     * @param texts      the texts to translate, at most {@value #MAX_BATCH_SIZE}
     * @param targetLang the target language code (e.g. "en", "fr")
     * @param sourceLang the source language code, or {@code null} to let the server detect it
     * @return the translated texts, in the order of {@code texts}
     * @throws LibreTranslateException  if the translation fails or a language is unsupported
     * @throws IllegalArgumentException if {@code texts} or {@code targetLang} is invalid
     */
    public List<String> translateBatch(List<String> texts, String targetLang, String sourceLang)
            throws LibreTranslateException {
        return translateAll(batch(texts), targetLang, sourceLang);
    }

    /**
     * Asynchronously translates a text, letting the server detect the source language.
     *
     * @param text       the text to translate
     * @param targetLang the target language code (e.g. "en", "fr")
     * @return a future completing with the translated text, or failing with a
     *         {@link LibreTranslateException} as cause
     * @throws IllegalArgumentException if {@code text} or {@code targetLang} is null or blank
     */
    public CompletableFuture<String> translateTextAsync(String text, String targetLang) {
        return translateTextAsync(text, targetLang, null);
    }

    /**
     * Asynchronously translates a text.
     *
     * @param text       the text to translate
     * @param targetLang the target language code (e.g. "en", "fr")
     * @param sourceLang the source language code, or {@code null} to let the server detect it
     * @return a future completing with the translated text, or failing with a
     *         {@link LibreTranslateException} as cause
     * @throws IllegalArgumentException if {@code text} or {@code targetLang} is null or blank
     */
    public CompletableFuture<String> translateTextAsync(String text, String targetLang, String sourceLang) {
        return translateAllAsync(singleText(text), targetLang, sourceLang).thenApply(List::getFirst);
    }

    /**
     * Asynchronously translates several texts in a single API call.
     *
     * @param texts      the texts to translate, at most {@value #MAX_BATCH_SIZE}
     * @param targetLang the target language code (e.g. "en", "de")
     * @param sourceLang the source language code, or {@code null} to let the server detect it
     * @return a future completing with the translated texts in the order of {@code texts}, or
     *         failing with a {@link LibreTranslateException} as cause
     * @throws IllegalArgumentException if {@code texts} or {@code targetLang} is invalid
     */
    public CompletableFuture<List<String>> translateBatchAsync(List<String> texts, String targetLang,
                                                               String sourceLang) {
        return translateAllAsync(batch(texts), targetLang, sourceLang);
    }

    /**
     * Returns the client used to call the API.
     *
     * @return the underlying client
     */
    public LibreTranslateClient getClient() {
        return client;
    }

    /**
     * Returns the registry used to validate languages, e.g. to load the languages of the server
     * with {@link LanguageRegistry#fetchFromApi(String)}.
     *
     * @return the language registry
     */
    public LanguageRegistry getLanguageRegistry() {
        return languageRegistry;
    }

    /**
     * Releases the resources of the underlying client. Equivalent to {@link #close()}.
     */
    public void shutdown() {
        close();
    }

    /**
     * Releases the resources of the underlying client.
     */
    @Override
    public void close() {
        client.close();
    }

    private List<String> translateAll(List<String> texts, String targetLang, String sourceLang)
            throws LibreTranslateException {
        TranslationRequest request = buildRequest(texts, targetLang, sourceLang);
        return extractTexts(client.translate(request), texts.size());
    }

    private CompletableFuture<List<String>> translateAllAsync(List<String> texts, String targetLang,
                                                              String sourceLang) {
        TranslationRequest request;
        try {
            request = buildRequest(texts, targetLang, sourceLang);
        } catch (LibreTranslateException e) {
            return CompletableFuture.failedFuture(e);
        }
        return client.translateAsync(request).thenApply(response -> {
            try {
                return extractTexts(response, texts.size());
            } catch (LibreTranslateException e) {
                throw new CompletionException(e);
            }
        });
    }

    private TranslationRequest buildRequest(List<String> texts, String targetLang, String sourceLang)
            throws LibreTranslateException {
        if (targetLang == null || targetLang.isBlank()) {
            throw new IllegalArgumentException("Target language must not be null or empty");
        }
        return new TranslationRequestBuilder()
                .addTexts(texts)
                .setTargetLang(resolveTargetLanguage(targetLang))
                .setSourceLang(resolveSourceLanguage(sourceLang))
                .build();
    }

    private String resolveTargetLanguage(String targetLang) throws LibreTranslateException {
        return languageRegistry.resolve(targetLang)
                .filter(code -> !Language.AUTO.getCode().equals(code))
                .orElseThrow(() -> new LibreTranslateException("Unsupported target language: " + targetLang));
    }

    private String resolveSourceLanguage(String sourceLang) throws LibreTranslateException {
        if (sourceLang == null || sourceLang.isBlank()) {
            return null;
        }
        return languageRegistry.resolve(sourceLang)
                .orElseThrow(() -> new LibreTranslateException("Unsupported source language: " + sourceLang));
    }

    private static List<String> extractTexts(TranslationResponse response, int expectedCount)
            throws LibreTranslateException {
        List<Translation> translations = response.translations();
        if (translations.size() != expectedCount) {
            throw new LibreTranslateException("Invalid translation count: expected %d, got %d"
                    .formatted(expectedCount, translations.size()));
        }
        return translations.stream().map(Translation::text).toList();
    }

    private static List<String> singleText(String text) {
        if (text == null || text.isBlank()) {
            throw new IllegalArgumentException("Text to translate must not be null or empty");
        }
        return List.of(text);
    }

    private static List<String> batch(List<String> texts) {
        if (texts == null || texts.isEmpty()) {
            throw new IllegalArgumentException("Text batch to translate must not be null or empty");
        }
        if (texts.size() > MAX_BATCH_SIZE) {
            throw new IllegalArgumentException("Batch size exceeds maximum of " + MAX_BATCH_SIZE);
        }
        return texts;
    }
}
