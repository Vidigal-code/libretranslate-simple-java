package com.java.vidigal.code.test.language;

import com.java.vidigal.code.language.Language;
import com.java.vidigal.code.language.LanguageRegistry;
import com.java.vidigal.code.test.support.StubServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.IOException;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LanguageRegistryTest {

    private LanguageRegistry registry;

    @BeforeEach
    void setUp() {
        registry = new LanguageRegistry();
    }

    @Nested
    @DisplayName("Default state and lookups")
    class Lookups {

        @Test
        void shouldSupportEveryDefaultLanguage() {
            for (Language language : Language.values()) {
                assertTrue(registry.isSupported(language.getCode()), language.name());
            }
            assertEquals(Language.values().length, registry.getSupportedLanguageCount());
            assertFalse(registry.isSupported("xx"));
        }

        @ParameterizedTest
        @NullAndEmptySource
        @ValueSource(strings = "   ")
        void shouldNotSupportMissingCodes(String code) {
            assertFalse(registry.isSupported(code));
            assertEquals(Optional.empty(), registry.resolve(code));
        }

        @Test
        void shouldResolveCodesIgnoringCase() {
            assertEquals(Optional.of("en"), registry.resolve("EN"));
            assertEquals(Optional.of("pt-BR"), registry.resolve(" pt-br "));
            assertEquals(Optional.of("zh-Hans"), registry.resolve("ZH-HANS"));
            assertEquals(Optional.empty(), registry.resolve("xx"));
        }

        @Test
        void shouldExposeAnImmutableSnapshot() {
            Set<String> languages = registry.getAllSupportedLanguages();

            assertTrue(languages.contains("pt-BR"));
            assertThrows(UnsupportedOperationException.class, () -> languages.add("xx"));
        }
    }

    @Nested
    @DisplayName("Language management")
    class Management {

        @Test
        void shouldAddAndRemoveLanguages() {
            int initialCount = registry.getSupportedLanguageCount();

            registry.addLanguage("ZZ");
            assertTrue(registry.isSupported("zz"));
            assertEquals(initialCount + 1, registry.getSupportedLanguageCount());

            registry.removeLanguage("zz");
            assertFalse(registry.isSupported("ZZ"));
            assertEquals(initialCount, registry.getSupportedLanguageCount());
        }

        @ParameterizedTest
        @NullAndEmptySource
        @ValueSource(strings = "   ")
        void shouldIgnoreMissingCodes(String code) {
            int initialCount = registry.getSupportedLanguageCount();

            registry.addLanguage(code);
            registry.removeLanguage(code);

            assertEquals(initialCount, registry.getSupportedLanguageCount());
        }

        @Test
        void shouldResetToDefaults() {
            registry.addLanguage("custom");
            registry.removeLanguage("en");

            registry.resetToDefaults();

            assertFalse(registry.isSupported("custom"));
            assertTrue(registry.isSupported("en"));
            assertFalse(registry.hasFetchedFromApi());
        }
    }

    @Nested
    @DisplayName("Fetching languages from the API")
    class Fetching {

        private static final String LANGUAGES = """
                [{"code":"en","name":"English","targets":["tlh"]},
                 {"code":"tlh","name":"Klingon","targets":["en"]},
                 {"code":"sr-Latn","name":"Serbian (Latin)","targets":["en"]},
                 {"code":" ","name":"Blank"},
                 {"name":"Missing code"}]""";

        private StubServer server;

        @BeforeEach
        void startServer() throws IOException {
            server = new StubServer();
        }

        @AfterEach
        void stopServer() {
            server.close();
        }

        @Test
        void shouldAddLanguagesPublishedByTheServer() {
            server.enqueue(200, LANGUAGES);

            assertTrue(registry.fetchFromApi(server.baseUrl()).join());

            assertTrue(registry.isSupported("tlh"));
            assertEquals(Optional.of("sr-Latn"), registry.resolve("SR-LATN"));
            assertEquals(Language.values().length + 2, registry.getSupportedLanguageCount());
            assertTrue(registry.hasFetchedFromApi());
            assertEquals("GET", server.lastRequest().method());
            assertEquals("/languages", server.lastRequest().path());
        }

        @ParameterizedTest
        @ValueSource(strings = {"/", "/translate", "/translate/"})
        void shouldAcceptBaseUrlAndTranslateEndpoint(String suffix) {
            server.enqueue(200, "[]");

            assertTrue(registry.fetchFromApi(server.baseUrl() + suffix).join());

            assertEquals("/languages", server.lastRequest().path());
        }

        @Test
        void shouldFetchOnlyOnce() {
            server.enqueue(200, "[]");

            registry.fetchFromApi(server.baseUrl()).join();
            assertTrue(registry.fetchFromApi(server.baseUrl()).join());

            assertEquals(1, server.requestCount());
        }

        @Test
        void shouldFetchAgainAfterResettingTheFlag() {
            server.enqueue(200, "[]");

            registry.fetchFromApi(server.baseUrl()).join();
            registry.resetApiFetchFlag();
            assertFalse(registry.hasFetchedFromApi());
            registry.fetchFromApi(server.baseUrl()).join();

            assertEquals(2, server.requestCount());
        }

        @Test
        void shouldAllowRetryAfterServerError() {
            server.enqueue(500, "{\"error\":\"boom\"}").enqueue(200, LANGUAGES);

            assertFalse(registry.fetchFromApi(server.baseUrl()).join());
            assertFalse(registry.isSupported("tlh"));
            assertFalse(registry.hasFetchedFromApi());

            assertTrue(registry.fetchFromApi(server.baseUrl()).join());
            assertTrue(registry.isSupported("tlh"));
        }

        @ParameterizedTest
        @ValueSource(strings = {"not json", "{\"code\":\"tlh\"}"})
        void shouldReportUnexpectedResponses(String body) {
            server.enqueue(200, body);

            assertFalse(registry.fetchFromApi(server.baseUrl()).join());
            assertFalse(registry.hasFetchedFromApi());
        }

        @Test
        void shouldReportConnectionFailures() {
            String baseUrl = server.baseUrl();
            server.close();

            assertFalse(registry.fetchFromApi(baseUrl).join());
            assertFalse(registry.hasFetchedFromApi());
        }

        @ParameterizedTest
        @NullAndEmptySource
        @ValueSource(strings = {" ", "http://bad host"})
        void shouldRejectInvalidApiUrl(String apiUrl) {
            assertThrows(IllegalArgumentException.class, () -> registry.fetchFromApi(apiUrl));
            assertFalse(registry.hasFetchedFromApi());
        }
    }

    @Test
    void shouldRequireAnHttpClient() {
        assertThrows(NullPointerException.class, () -> new LanguageRegistry(null));
    }
}
