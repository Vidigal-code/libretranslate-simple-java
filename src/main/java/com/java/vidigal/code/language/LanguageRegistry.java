package com.java.vidigal.code.language;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Thread-safe registry of the language codes accepted for translation.
 * <p>
 * It starts with the languages of {@link Language} and can be extended manually or with the list
 * published by a LibreTranslate server. Lookups ignore case and return the code exactly as the
 * server spells it (e.g. {@code "PT-br"} resolves to {@code "pt-BR"}).
 * </p>
 *
 * @author Vidigal
 */
public class LanguageRegistry {

    private static final Logger logger = LoggerFactory.getLogger(LanguageRegistry.class);
    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final String LANGUAGES_PATH = "/languages";
    private static final String TRANSLATE_PATH = "/translate";
    private static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(10);
    private static final int HTTP_OK = 200;

    /** Normalized (lower-case) code mapped to the code as spelled by the API. */
    private final Map<String, String> supportedLanguages = new ConcurrentHashMap<>();
    private final AtomicBoolean fetchedFromApi = new AtomicBoolean(false);
    private final HttpClient httpClient;

    /**
     * Creates a registry with the default languages and a default HTTP client.
     */
    public LanguageRegistry() {
        this(HttpClient.newHttpClient());
    }

    /**
     * Creates a registry with the default languages.
     *
     * @param httpClient the HTTP client used by {@link #fetchFromApi(String)}
     * @throws NullPointerException if {@code httpClient} is null
     */
    public LanguageRegistry(HttpClient httpClient) {
        this.httpClient = Objects.requireNonNull(httpClient, "httpClient");
        loadDefaults();
    }

    /**
     * Loads the languages supported by a LibreTranslate server and adds them to the registry.
     * <p>
     * The request is sent only once; later calls complete immediately until the registry is
     * reset or the fetch fails. Failures are logged and reported as {@code false}.
     * </p>
     *
     * @param apiUrl the server base URL (e.g. {@code https://libretranslate.com}); the translate
     *               endpoint URL ending in {@code /translate} is accepted as well
     * @return a future completing with {@code true} if the languages are loaded
     * @throws IllegalArgumentException if {@code apiUrl} is null, blank or not a valid URI
     */
    public CompletableFuture<Boolean> fetchFromApi(String apiUrl) {
        URI languagesUri = languagesUri(apiUrl);
        if (fetchedFromApi.getAndSet(true)) {
            logger.debug("Languages already fetched from API, skipping");
            return CompletableFuture.completedFuture(true);
        }
        HttpRequest request = HttpRequest.newBuilder(languagesUri)
                .timeout(REQUEST_TIMEOUT)
                .header("Accept", "application/json")
                .GET()
                .build();
        return httpClient.sendAsync(request, HttpResponse.BodyHandlers.ofString())
                .thenApply(this::registerLanguages)
                .exceptionally(error -> {
                    logger.error("Failed to fetch languages from {}", languagesUri, error);
                    return false;
                })
                .thenApply(loaded -> {
                    fetchedFromApi.set(loaded);
                    return loaded;
                });
    }

    /**
     * Checks whether a language code is supported, ignoring case.
     *
     * @param code the language code (e.g. "EN", "fr")
     * @return {@code true} if the code is supported
     */
    public boolean isSupported(String code) {
        return resolve(code).isPresent();
    }

    /**
     * Returns the supported code matching the given one, spelled as the API expects it.
     *
     * @param code the language code in any case
     * @return the canonical code, or empty if the language is not supported
     */
    public Optional<String> resolve(String code) {
        if (code == null || code.isBlank()) {
            return Optional.empty();
        }
        return Optional.ofNullable(supportedLanguages.get(Language.normalize(code)));
    }

    /**
     * Adds a language code. Null or blank codes are ignored.
     *
     * @param code the language code to add
     */
    public void addLanguage(String code) {
        if (code != null && !code.isBlank()) {
            supportedLanguages.put(Language.normalize(code), code.strip());
        }
    }

    /**
     * Removes a language code. Null or blank codes are ignored.
     *
     * @param code the language code to remove
     */
    public void removeLanguage(String code) {
        if (code != null && !code.isBlank()) {
            supportedLanguages.remove(Language.normalize(code));
        }
    }

    /**
     * Restores the default languages of {@link Language} and allows a new API fetch.
     */
    public void resetToDefaults() {
        loadDefaults();
    }

    /**
     * Returns a snapshot of the supported language codes.
     *
     * @return an unmodifiable set of language codes
     */
    public Set<String> getAllSupportedLanguages() {
        return Set.copyOf(supportedLanguages.values());
    }

    /**
     * Returns the number of supported languages.
     *
     * @return the number of supported languages
     */
    public int getSupportedLanguageCount() {
        return supportedLanguages.size();
    }

    /**
     * Tells whether the languages were loaded (or are being loaded) from the API.
     *
     * @return {@code true} if a fetch succeeded or is in progress
     */
    public boolean hasFetchedFromApi() {
        return fetchedFromApi.get();
    }

    /**
     * Allows {@link #fetchFromApi(String)} to query the server again.
     */
    public void resetApiFetchFlag() {
        fetchedFromApi.set(false);
    }

    private void loadDefaults() {
        supportedLanguages.clear();
        for (Language language : Language.values()) {
            supportedLanguages.put(Language.normalize(language.getCode()), language.getCode());
        }
        fetchedFromApi.set(false);
    }

    private boolean registerLanguages(HttpResponse<String> response) {
        int status = response.statusCode();
        String body = response.body();
        if (status != HTTP_OK) {
            logger.error("Failed to fetch languages, status: {}, body: {}", status, body);
            return false;
        }
        JsonNode languages = JSON.readTree(body);
        if (!languages.isArray()) {
            logger.error("Unexpected languages response: {}", body);
            return false;
        }
        int added = 0;
        for (JsonNode language : languages) {
            JsonNode code = language.get("code");
            if (code != null && code.isString() && !code.stringValue().isBlank()) {
                addLanguage(code.stringValue());
                added++;
            }
        }
        logger.info("Fetched {} languages from API", added);
        return true;
    }

    private static URI languagesUri(String apiUrl) {
        if (apiUrl == null || apiUrl.isBlank()) {
            throw new IllegalArgumentException("API URL cannot be null or blank");
        }
        String baseUrl = apiUrl.strip();
        while (baseUrl.endsWith("/")) {
            baseUrl = baseUrl.substring(0, baseUrl.length() - 1);
        }
        if (baseUrl.endsWith(TRANSLATE_PATH)) {
            baseUrl = baseUrl.substring(0, baseUrl.length() - TRANSLATE_PATH.length());
        }
        return URI.create(baseUrl + LANGUAGES_PATH);
    }
}
