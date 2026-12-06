package com.java.vidigal.code.client;

import com.java.vidigal.code.exception.LibreTranslateApiException;
import com.java.vidigal.code.exception.LibreTranslateException;
import com.java.vidigal.code.language.Language;
import com.java.vidigal.code.request.Translation;
import com.java.vidigal.code.request.TranslationRequest;
import com.java.vidigal.code.request.TranslationResponse;
import com.java.vidigal.code.utilities.config.LibreTranslateConfig;
import com.java.vidigal.code.utilities.ratelimit.TokenBucketRateLimiter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.concurrent.atomic.LongAdder;
import java.util.stream.Collectors;

/**
 * Thread-safe {@link LibreTranslateClient} built on {@link HttpClient}.
 * <p>
 * Every translation goes through a token bucket rate limiter, is retried on transient failures
 * (I/O errors and HTTP 429, 500, 502, 503 and 504) and is guarded by a circuit breaker.
 * Asynchronous translations run on virtual threads.
 * </p>
 *
 * @author Vidigal
 */
public final class LibreTranslateClientImpl implements LibreTranslateClient {

    private static final Logger logger = LoggerFactory.getLogger(LibreTranslateClientImpl.class);
    private static final JsonMapper JSON = JsonMapper.builder().build();

    private static final int HTTP_OK = 200;
    private static final int HTTP_TOO_MANY_REQUESTS = 429;
    private static final Set<Integer> RETRYABLE_STATUS_CODES = Set.of(HTTP_TOO_MANY_REQUESTS, 500, 502, 503, 504);
    private static final String USER_AGENT = "libretranslate-simple-java";
    private static final String TEXT_FORMAT = "text";
    private static final Duration SHUTDOWN_TIMEOUT = Duration.ofSeconds(60);
    private static final int MAX_ERROR_BODY_LENGTH = 500;
    private static final double NANOS_PER_MILLI = 1_000_000.0;

    private static final Set<LibreTranslateClientImpl> CLOSED_ON_JVM_SHUTDOWN = ConcurrentHashMap.newKeySet();
    private static final AtomicBoolean SHUTDOWN_HOOK_REGISTERED = new AtomicBoolean(false);

    private final HttpClient httpClient;
    private final boolean ownsHttpClient;
    private final TokenBucketRateLimiter rateLimiter;
    private final CircuitBreaker circuitBreaker;
    private final ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor();
    private final AtomicBoolean closed = new AtomicBoolean(false);

    private final LongAdder successCount = new LongAdder();
    private final LongAdder failureCount = new LongAdder();
    private final LongAdder totalLatencyNanos = new LongAdder();
    private final Map<String, LongAdder> errorCounts = new ConcurrentHashMap<>();

    private final AtomicReference<LibreTranslateConfig> config;

    /**
     * Creates a client with its own HTTP client, which is released by {@link #close()}.
     *
     * @param config the client configuration
     * @throws IllegalArgumentException if {@code config} is null
     */
    public LibreTranslateClientImpl(LibreTranslateConfig config) {
        this(config, newHttpClient(config), true);
    }

    /**
     * Creates a client using the given HTTP client, which remains owned by the caller.
     *
     * @param config     the client configuration
     * @param httpClient the HTTP client used to call the API
     * @throws IllegalArgumentException if {@code config} is null
     * @throws NullPointerException     if {@code httpClient} is null
     */
    public LibreTranslateClientImpl(LibreTranslateConfig config, HttpClient httpClient) {
        this(config, httpClient, false);
    }

    private LibreTranslateClientImpl(LibreTranslateConfig config, HttpClient httpClient, boolean ownsHttpClient) {
        this.config = new AtomicReference<>(requireConfig(config));
        this.httpClient = Objects.requireNonNull(httpClient, "httpClient");
        this.ownsHttpClient = ownsHttpClient;
        this.rateLimiter = new TokenBucketRateLimiter(config.getMaxRequestsPerSecond(), config.getRateLimitCooldown());
        this.circuitBreaker = new CircuitBreaker(config.getCircuitBreakerFailureThreshold(),
                Duration.ofMillis(config.getCircuitBreakerResetTimeout()));
        if (config.isClosedThreadAuto()) {
            closeOnJvmShutdown(this);
        }
    }

    /**
     * Replaces the configuration used by the next requests.
     * <p>
     * The endpoint, API key, response timeout, retry and rate limit settings take effect
     * immediately. The connection timeout and the circuit breaker settings are fixed when the
     * client is created.
     * </p>
     *
     * @param newConfig the new configuration
     * @throws IllegalArgumentException if {@code newConfig} is null
     */
    public void reloadConfig(LibreTranslateConfig newConfig) {
        this.config.set(requireConfig(newConfig));
        rateLimiter.update(newConfig.getMaxRequestsPerSecond(), newConfig.getRateLimitCooldown());
    }

    @Override
    public TranslationResponse translate(TranslationRequest request) throws LibreTranslateException {
        Objects.requireNonNull(request, "request");
        if (circuitBreaker.isOpen()) {
            recordFailure("CircuitBreakerOpen");
            throw new LibreTranslateException("Service temporarily unavailable: circuit breaker is open");
        }
        long startNanos = System.nanoTime();
        try {
            TranslationResponse response = sendWithRetry(request);
            circuitBreaker.recordSuccess();
            successCount.increment();
            return response;
        } catch (LibreTranslateApiException e) {
            recordFailure("HTTP_" + e.getStatusCode());
            if (isRetryable(e.getStatusCode())) {
                circuitBreaker.recordFailure();
            } else {
                // The server answered and rejected this particular request: it is healthy.
                circuitBreaker.recordSuccess();
            }
            throw e;
        } catch (IOException e) {
            recordFailure(e.getClass().getSimpleName());
            circuitBreaker.recordFailure();
            throw new LibreTranslateException("Translation request failed: " + e.getMessage(), e);
        } catch (JacksonException e) {
            recordFailure(e.getClass().getSimpleName());
            circuitBreaker.recordFailure();
            throw new LibreTranslateException("Invalid response from LibreTranslate API", e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            recordFailure(e.getClass().getSimpleName());
            throw new LibreTranslateException("Translation interrupted", e);
        } finally {
            totalLatencyNanos.add(System.nanoTime() - startNanos);
        }
    }

    @Override
    public CompletableFuture<TranslationResponse> translateAsync(TranslationRequest request) {
        Objects.requireNonNull(request, "request");
        try {
            return CompletableFuture.supplyAsync(() -> {
                try {
                    return translate(request);
                } catch (LibreTranslateException e) {
                    throw new CompletionException(e);
                }
            }, executor);
        } catch (RejectedExecutionException e) {
            return CompletableFuture.failedFuture(new LibreTranslateException("Client is closed", e));
        }
    }

    /**
     * Returns a snapshot of the client activity.
     *
     * @return the current statistics
     */
    public ClientStats getStats() {
        long successes = successCount.sum();
        long failures = failureCount.sum();
        long total = successes + failures;
        double averageLatencyMillis = total == 0 ? 0 : totalLatencyNanos.sum() / NANOS_PER_MILLI / total;
        Map<String, Long> errors = errorCounts.entrySet().stream()
                .collect(Collectors.toMap(Map.Entry::getKey, entry -> entry.getValue().sum()));
        return new ClientStats(successes, failures, averageLatencyMillis, errors);
    }

    /**
     * {@inheritDoc}
     * <p>
     * Pending asynchronous translations get up to 60 seconds to finish before being cancelled.
     * </p>
     */
    @Override
    public void close() {
        if (!closed.compareAndSet(false, true)) {
            return;
        }
        CLOSED_ON_JVM_SHUTDOWN.remove(this);
        executor.shutdown();
        try {
            if (!executor.awaitTermination(SHUTDOWN_TIMEOUT.toSeconds(), TimeUnit.SECONDS)) {
                logger.warn("Pending translations did not finish in time and were cancelled");
                executor.shutdownNow();
            }
        } catch (InterruptedException _) {
            executor.shutdownNow();
            Thread.currentThread().interrupt();
        }
        if (ownsHttpClient) {
            httpClient.shutdown();
        }
    }

    private TranslationResponse sendWithRetry(TranslationRequest request)
            throws IOException, InterruptedException, LibreTranslateException {
        LibreTranslateConfig current = config.get();
        int maxRetries = current.isRetryEnabled() ? current.getMaxRetries() : 0;
        for (int retry = 1; retry <= maxRetries; retry++) {
            try {
                return send(request, current);
            } catch (LibreTranslateApiException e) {
                if (!isRetryable(e.getStatusCode())) {
                    throw e;
                }
                logger.warn("Translation request failed with status {}", e.getStatusCode());
            } catch (IOException e) {
                logger.warn("Translation request failed", e);
            }
            long delayMillis = current.getRetryStrategy().getNextDelay(retry);
            logger.warn("Retrying translation request in {} ms (retry {}/{})", delayMillis, retry, maxRetries);
            Thread.sleep(delayMillis);
        }
        return send(request, current);
    }

    private TranslationResponse send(TranslationRequest request, LibreTranslateConfig current)
            throws IOException, InterruptedException, LibreTranslateException {
        rateLimiter.acquire();
        HttpRequest httpRequest = HttpRequest.newBuilder(URI.create(current.getApiUrl()))
                .timeout(Duration.ofMillis(current.getSocketTimeout()))
                .header("Content-Type", "application/json")
                .header("Accept", "application/json")
                .header("User-Agent", USER_AGENT)
                .POST(HttpRequest.BodyPublishers.ofString(toJson(request, current.getApiKey())))
                .build();

        HttpResponse<String> response = httpClient.send(httpRequest, HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() == HTTP_TOO_MANY_REQUESTS) {
            rateLimiter.cooldown();
        }
        if (response.statusCode() != HTTP_OK) {
            throw new LibreTranslateApiException("LibreTranslate API request failed with status %d: %s"
                    .formatted(response.statusCode(), errorMessage(response.body())), response.statusCode());
        }
        return parseResponse(response.body());
    }

    private static String toJson(TranslationRequest request, String apiKey) {
        ObjectNode body = JSON.createObjectNode();
        ArrayNode texts = body.putArray("q");
        request.texts().forEach(texts::add);
        body.put("source", request.sourceLang() != null ? request.sourceLang() : Language.AUTO.getCode());
        body.put("target", request.targetLang());
        body.put("format", TEXT_FORMAT);
        if (apiKey != null) {
            body.put("api_key", apiKey);
        }
        return JSON.writeValueAsString(body);
    }

    private static TranslationResponse parseResponse(String body) throws LibreTranslateException {
        JsonNode root = JSON.readTree(body);
        JsonNode translatedText = root.path("translatedText");
        JsonNode detectedLanguage = root.path("detectedLanguage");

        List<Translation> translations = new ArrayList<>();
        if (translatedText.isString()) {
            translations.add(new Translation(translatedText.stringValue(), detectedLanguageAt(detectedLanguage, 0)));
        } else if (translatedText.isArray()) {
            for (int i = 0; i < translatedText.size(); i++) {
                JsonNode text = translatedText.get(i);
                if (!text.isString()) {
                    throw new LibreTranslateException(
                            "Unexpected response from LibreTranslate API: translatedText[" + i + "] is not a string");
                }
                translations.add(new Translation(text.stringValue(), detectedLanguageAt(detectedLanguage, i)));
            }
        } else {
            throw new LibreTranslateException("Unexpected response from LibreTranslate API: translatedText is missing");
        }
        return new TranslationResponse(translations);
    }

    /**
     * Reads the language detected for the text at the given index. The API returns either one
     * {@code {"language": ..., "confidence": ...}} object or, for batches, one object per text.
     */
    private static String detectedLanguageAt(JsonNode detectedLanguage, int index) {
        JsonNode detection = detectedLanguage.isArray() ? detectedLanguage.path(index) : detectedLanguage;
        JsonNode language = detection.path("language");
        return language.isString() ? language.stringValue() : null;
    }

    private static String errorMessage(String body) {
        try {
            JsonNode error = JSON.readTree(body).path("error");
            if (error.isString()) {
                return error.stringValue();
            }
        } catch (JacksonException e) {
            logger.debug("Error response is not JSON", e);
        }
        return body.length() <= MAX_ERROR_BODY_LENGTH ? body : body.substring(0, MAX_ERROR_BODY_LENGTH) + "...";
    }

    private static boolean isRetryable(int statusCode) {
        return RETRYABLE_STATUS_CODES.contains(statusCode);
    }

    private void recordFailure(String errorType) {
        failureCount.increment();
        errorCounts.computeIfAbsent(errorType, key -> new LongAdder()).increment();
    }

    private static LibreTranslateConfig requireConfig(LibreTranslateConfig config) {
        if (config == null) {
            throw new IllegalArgumentException("Configuration cannot be null");
        }
        return config;
    }

    private static HttpClient newHttpClient(LibreTranslateConfig config) {
        return HttpClient.newBuilder()
                .connectTimeout(Duration.ofMillis(requireConfig(config).getConnectionTimeout()))
                .build();
    }

    private static void closeOnJvmShutdown(LibreTranslateClientImpl client) {
        CLOSED_ON_JVM_SHUTDOWN.add(client);
        if (SHUTDOWN_HOOK_REGISTERED.compareAndSet(false, true)) {
            Runtime.getRuntime().addShutdownHook(new Thread(
                    () -> List.copyOf(CLOSED_ON_JVM_SHUTDOWN).forEach(LibreTranslateClientImpl::close),
                    "libretranslate-client-shutdown"));
        }
    }
}
