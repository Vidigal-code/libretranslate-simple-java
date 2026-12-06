package com.java.vidigal.code.test.client;

import com.java.vidigal.code.client.ClientStats;
import com.java.vidigal.code.client.LibreTranslateClientImpl;
import com.java.vidigal.code.exception.LibreTranslateApiException;
import com.java.vidigal.code.exception.LibreTranslateException;
import com.java.vidigal.code.request.Translation;
import com.java.vidigal.code.request.TranslationRequest;
import com.java.vidigal.code.request.TranslationResponse;
import com.java.vidigal.code.test.support.StubServer;
import com.java.vidigal.code.utilities.config.LibreTranslateConfig;
import com.java.vidigal.code.utilities.config.LibreTranslateConfigBuilder;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Tests {@link LibreTranslateClientImpl} against a local HTTP server.
 */
class LibreTranslateClientImplTest {

    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final TranslationRequest HELLO = new TranslationRequest(List.of("Hello"), "es", "en");
    private static final String HOLA = "{\"translatedText\":[\"Hola\"]}";
    private static final String UNAVAILABLE = "{\"error\":\"Service unavailable\"}";

    private StubServer server;
    private LibreTranslateClientImpl client;

    @BeforeEach
    void startServer() throws IOException {
        server = new StubServer();
    }

    @AfterEach
    void tearDown() {
        if (client != null) {
            client.close();
        }
        server.close();
    }

    /** Fast defaults: retries without waiting and a circuit breaker that does not interfere. */
    private LibreTranslateConfigBuilder config() {
        return LibreTranslateConfig.builder()
                .apiUrl(server.translateUrl())
                .maxRequestsPerSecond(100)
                .rateLimitCooldown(0)
                .retryStrategy(attempt -> 1)
                .circuitBreakerFailureThreshold(100);
    }

    private LibreTranslateClientImpl clientWith(LibreTranslateConfigBuilder builder) {
        client = new LibreTranslateClientImpl(builder.build());
        return client;
    }

    @Nested
    @DisplayName("Request and response mapping")
    class Mapping {

        @Test
        void shouldSendTheRequestExpectedByTheApi() throws Exception {
            server.enqueue(200, "{\"translatedText\":[\"Hola\",\"Mundo\"]}");
            clientWith(config().apiKey("secret-key"));

            client.translate(new TranslationRequest(List.of("Hello", "World"), "es", "en"));

            StubServer.Request request = server.lastRequest();
            JsonNode body = JSON.readTree(request.body());
            assertEquals("POST", request.method());
            assertEquals("/translate", request.path());
            assertEquals(List.of("Hello", "World"), List.of(body.get("q").get(0).stringValue(), body.get("q").get(1).stringValue()));
            assertEquals("en", body.get("source").stringValue());
            assertEquals("es", body.get("target").stringValue());
            assertEquals("text", body.get("format").stringValue());
            assertEquals("secret-key", body.get("api_key").stringValue());
        }

        @Test
        void shouldOmitApiKeyAndDetectSourceLanguageWhenNotConfigured() throws Exception {
            server.enqueue(200, HOLA);
            clientWith(config());

            client.translate(new TranslationRequest(List.of("Hello"), "es", null));

            JsonNode body = JSON.readTree(server.lastRequest().body());
            assertFalse(body.has("api_key"), "No API key should be sent when none is configured");
            assertEquals("auto", body.get("source").stringValue());
        }

        @Test
        void shouldReturnTranslationsInOrder() throws Exception {
            server.enqueue(200, "{\"translatedText\":[\"Hola\",\"Mundo\"]}");
            clientWith(config());

            TranslationResponse response = client.translate(new TranslationRequest(List.of("Hello", "World"), "es", "en"));

            assertEquals(List.of(new Translation("Hola", null), new Translation("Mundo", null)), response.translations());
        }

        @Test
        void shouldReadDetectedLanguageOfEachBatchElement() throws Exception {
            server.enqueue(200, """
                    {"translatedText":["Hola","Mundo"],
                     "detectedLanguage":[{"confidence":90.0,"language":"en"},{"confidence":80.0,"language":"de"}]}""");
            clientWith(config());

            TranslationResponse response = client.translate(new TranslationRequest(List.of("Hello", "Welt"), "es", null));

            assertEquals("en", response.translations().get(0).detectedSourceLanguage());
            assertEquals("de", response.translations().get(1).detectedSourceLanguage());
        }

        @Test
        void shouldReadSingleTextResponse() throws Exception {
            server.enqueue(200, "{\"translatedText\":\"Hola\",\"detectedLanguage\":{\"confidence\":90.0,\"language\":\"en\"}}");
            clientWith(config());

            TranslationResponse response = client.translate(HELLO);

            assertEquals(List.of(new Translation("Hola", "en")), response.translations());
        }

        @ParameterizedTest
        @ValueSource(strings = {"not json", "{\"other\":1}", "{\"translatedText\":[1]}", "{\"translatedText\":42}"})
        void shouldRejectUnexpectedResponses(String body) {
            server.enqueue(200, body);
            clientWith(config());

            assertThrows(LibreTranslateException.class, () -> client.translate(HELLO));
        }
    }

    @Nested
    @DisplayName("Errors and retries")
    class ErrorsAndRetries {

        @Test
        void shouldNotRetryClientErrors() {
            server.enqueue(400, "{\"error\":\"xx is not supported\"}");
            clientWith(config());

            LibreTranslateApiException exception = assertThrows(LibreTranslateApiException.class, () -> client.translate(HELLO));

            assertEquals(400, exception.getStatusCode());
            assertTrue(exception.getMessage().contains("xx is not supported"), exception.getMessage());
            assertEquals(1, server.requestCount());
        }

        @Test
        void shouldReportNonJsonErrorBody() {
            server.enqueue(403, "<html>Forbidden</html>");
            clientWith(config());

            LibreTranslateApiException exception = assertThrows(LibreTranslateApiException.class, () -> client.translate(HELLO));

            assertEquals(403, exception.getStatusCode());
            assertTrue(exception.getMessage().contains("Forbidden"), exception.getMessage());
        }

        @ParameterizedTest
        @ValueSource(ints = {429, 500, 502, 503, 504})
        void shouldRetryTransientErrors(int status) throws Exception {
            server.enqueue(status, UNAVAILABLE).enqueue(200, HOLA);
            clientWith(config().maxRetries(2));

            TranslationResponse response = client.translate(HELLO);

            assertEquals("Hola", response.translations().getFirst().text());
            assertEquals(2, server.requestCount());
        }

        @Test
        void shouldGiveUpAfterMaxRetries() {
            server.enqueue(503, UNAVAILABLE);
            clientWith(config().maxRetries(2));

            LibreTranslateApiException exception = assertThrows(LibreTranslateApiException.class, () -> client.translate(HELLO));

            assertEquals(503, exception.getStatusCode());
            assertEquals(3, server.requestCount(), "One attempt plus two retries");
        }

        @Test
        void shouldNotRetryWhenRetryIsDisabled() {
            server.enqueue(503, UNAVAILABLE);
            clientWith(config().enableRetry(false));

            assertThrows(LibreTranslateApiException.class, () -> client.translate(HELLO));
            assertEquals(1, server.requestCount());
        }

        @Test
        void shouldPauseRequestsAfterRateLimitResponse() throws Exception {
            server.enqueue(429, "{\"error\":\"Slowdown\"}").enqueue(200, HOLA);
            clientWith(config().rateLimitCooldown(300));

            long startNanos = System.nanoTime();
            client.translate(HELLO);
            long elapsedMillis = Duration.ofNanos(System.nanoTime() - startNanos).toMillis();

            assertTrue(elapsedMillis >= 250, "Retry should wait for the cooldown, took " + elapsedMillis + " ms");
        }

        @Test
        void shouldWrapConnectionFailures() {
            server.close();
            clientWith(config().enableRetry(false));

            LibreTranslateException exception = assertThrows(LibreTranslateException.class, () -> client.translate(HELLO));

            assertInstanceOf(IOException.class, exception.getCause());
        }

        @Test
        void shouldStopWhenInterrupted() {
            clientWith(config());
            Thread.currentThread().interrupt();
            try {
                LibreTranslateException exception = assertThrows(LibreTranslateException.class, () -> client.translate(HELLO));

                assertTrue(exception.getMessage().contains("interrupted"), exception.getMessage());
                assertTrue(Thread.currentThread().isInterrupted(), "Interrupt status should be preserved");
                assertEquals(0, server.requestCount());
            } finally {
                Thread.interrupted();
            }
        }
    }

    @Nested
    @DisplayName("Circuit breaker")
    class CircuitBreaking {

        @Test
        void shouldRejectRequestsAfterConsecutiveTransientFailures() {
            server.enqueue(503, UNAVAILABLE);
            clientWith(config().enableRetry(false).circuitBreakerFailureThreshold(2).circuitBreakerResetTimeout(600_000));

            assertThrows(LibreTranslateApiException.class, () -> client.translate(HELLO));
            assertThrows(LibreTranslateApiException.class, () -> client.translate(HELLO));
            LibreTranslateException rejected = assertThrows(LibreTranslateException.class, () -> client.translate(HELLO));

            assertTrue(rejected.getMessage().contains("circuit breaker is open"), rejected.getMessage());
            assertEquals(2, server.requestCount(), "The third request must not reach the server");
        }

        @Test
        void shouldNotOpenOnClientErrors() {
            server.enqueue(400, "{\"error\":\"bad request\"}");
            clientWith(config().circuitBreakerFailureThreshold(1));

            assertThrows(LibreTranslateApiException.class, () -> client.translate(HELLO));
            assertThrows(LibreTranslateApiException.class, () -> client.translate(HELLO));

            assertEquals(2, server.requestCount());
        }

        @Test
        void shouldRecoverOnceTheServerAnswersAgain() throws Exception {
            server.enqueue(503, UNAVAILABLE).enqueue(200, HOLA);
            clientWith(config().enableRetry(false).circuitBreakerFailureThreshold(1).circuitBreakerResetTimeout(0));

            assertThrows(LibreTranslateApiException.class, () -> client.translate(HELLO));

            assertEquals("Hola", client.translate(HELLO).translations().getFirst().text());
        }
    }

    @Nested
    @DisplayName("Asynchronous translation")
    class Async {

        @Test
        void shouldCompleteWithTheTranslation() {
            server.enqueue(200, HOLA);
            clientWith(config());

            TranslationResponse response = client.translateAsync(HELLO).join();

            assertEquals("Hola", response.translations().getFirst().text());
        }

        @Test
        void shouldFailWithTheApiExceptionAsCause() {
            server.enqueue(400, "{\"error\":\"bad request\"}");
            clientWith(config());

            CompletableFuture<TranslationResponse> future = client.translateAsync(HELLO);
            CompletionException exception = assertThrows(CompletionException.class, future::join);

            LibreTranslateApiException cause = assertInstanceOf(LibreTranslateApiException.class, exception.getCause());
            assertEquals(400, cause.getStatusCode());
        }

        @Test
        void shouldFailWhenTheClientIsClosed() {
            clientWith(config());
            client.close();

            CompletableFuture<TranslationResponse> future = client.translateAsync(HELLO);
            CompletionException exception = assertThrows(CompletionException.class, future::join);

            assertInstanceOf(LibreTranslateException.class, exception.getCause());
            assertEquals(0, server.requestCount());
        }
    }

    @Nested
    @DisplayName("Lifecycle, configuration and statistics")
    class Lifecycle {

        @Test
        void shouldRejectMissingArguments() {
            assertThrows(IllegalArgumentException.class, () -> new LibreTranslateClientImpl(null));
            LibreTranslateConfig validConfig = config().build();
            assertThrows(NullPointerException.class, () -> new LibreTranslateClientImpl(validConfig, null));
            clientWith(config());
            assertThrows(NullPointerException.class, () -> client.translate(null));
            assertThrows(NullPointerException.class, () -> client.translateAsync(null));
            assertThrows(IllegalArgumentException.class, () -> client.reloadConfig(null));
        }

        @Test
        void shouldUseTheProvidedHttpClientAndLeaveItOpen() throws Exception {
            server.enqueue(200, HOLA);
            try (HttpClient httpClient = HttpClient.newHttpClient()) {
                client = new LibreTranslateClientImpl(config().build(), httpClient);
                client.translate(HELLO);
                client.close();

                assertFalse(httpClient.isTerminated(), "A caller-provided HTTP client must not be shut down");
            }
        }

        @Test
        void shouldApplyReloadedConfiguration() throws Exception {
            server.enqueue(200, HOLA);
            clientWith(config().apiKey("old-key"));

            client.reloadConfig(config().apiKey("new-key").build());
            client.translate(HELLO);

            assertEquals("new-key", JSON.readTree(server.lastRequest().body()).get("api_key").stringValue());
        }

        @Test
        void shouldReportStatistics() throws Exception {
            server.enqueue(200, HOLA).enqueue(400, "{\"error\":\"bad request\"}");
            clientWith(config());

            assertEquals(new ClientStats(0, 0, 0, java.util.Map.of()), client.getStats());
            client.translate(HELLO);
            assertThrows(LibreTranslateApiException.class, () -> client.translate(HELLO));

            ClientStats stats = client.getStats();
            assertEquals(1, stats.successCount());
            assertEquals(1, stats.failureCount());
            assertEquals(1L, stats.errorCounts().get("HTTP_400"));
            assertNull(stats.errorCounts().get("HTTP_500"));
            assertTrue(stats.averageLatencyMillis() > 0);
        }

        @Test
        void shouldAllowClosingTwice() {
            clientWith(config().closedThreadAuto(true));

            client.close();

            assertDoesNotThrow(client::close);
        }
    }
}
