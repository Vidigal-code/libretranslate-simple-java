package com.java.vidigal.code.utilities.config;

import java.net.URI;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * Immutable settings of the LibreTranslate client: endpoint, credentials, timeouts, rate limit,
 * retries and circuit breaker. Create instances with {@link #builder()} or {@link #fromProperties()}.
 *
 * @see LibreTranslateConfigBuilder
 */
public final class LibreTranslateConfig {

    private static final String PROPERTY_PREFIX = "libretranslate.";

    private final String apiUrl;
    private final String apiKey;
    private final int connectionTimeout;
    private final int socketTimeout;
    private final int maxRequestsPerSecond;
    private final int maxRetries;
    private final long rateLimitCooldown;
    private final boolean retryEnabled;
    private final RetryStrategy retryStrategy;
    private final boolean closedThreadAuto;
    private final int circuitBreakerFailureThreshold;
    private final long circuitBreakerResetTimeout;

    LibreTranslateConfig(LibreTranslateConfigBuilder builder) {
        this.apiUrl = requireHttpUrl(builder.apiUrl);
        this.apiKey = builder.apiKey;
        this.connectionTimeout = builder.connectionTimeout;
        this.socketTimeout = builder.socketTimeout;
        this.maxRequestsPerSecond = builder.maxRequestsPerSecond;
        this.maxRetries = builder.maxRetries;
        this.rateLimitCooldown = builder.rateLimitCooldown;
        this.retryEnabled = builder.retryEnabled;
        this.retryStrategy = builder.retryStrategy;
        this.closedThreadAuto = builder.closedThreadAuto;
        this.circuitBreakerFailureThreshold = builder.circuitBreakerFailureThreshold;
        this.circuitBreakerResetTimeout = builder.circuitBreakerResetTimeout;
    }

    /**
     * Creates a builder with the default settings.
     *
     * @return a new {@link LibreTranslateConfigBuilder}
     */
    public static LibreTranslateConfigBuilder builder() {
        return new LibreTranslateConfigBuilder();
    }

    /**
     * Creates a configuration from system properties or environment variables.
     * <p>
     * Each setting is read from the system property first and then from the environment variable
     * with the same name in upper case and underscores (e.g. {@code libretranslate.api.url} or
     * {@code LIBRETRANSLATE_API_URL}); settings that are not defined keep their default value.
     * </p>
     * <ul>
     *     <li>{@code libretranslate.api.url} (required)</li>
     *     <li>{@code libretranslate.auth.key}</li>
     *     <li>{@code libretranslate.connection.timeout}</li>
     *     <li>{@code libretranslate.socket.timeout}</li>
     *     <li>{@code libretranslate.max.requests.per.second}</li>
     *     <li>{@code libretranslate.max.retries}</li>
     *     <li>{@code libretranslate.rate.limit.cooldown}</li>
     *     <li>{@code libretranslate.retry.enabled}</li>
     *     <li>{@code libretranslate.closed.thread.auto}</li>
     *     <li>{@code libretranslate.circuit.breaker.failure.threshold}</li>
     *     <li>{@code libretranslate.circuit.breaker.reset.timeout}</li>
     * </ul>
     *
     * @return the configuration
     * @throws IllegalArgumentException if the API URL is missing or a value is invalid
     */
    public static LibreTranslateConfig fromProperties() {
        LibreTranslateConfigBuilder builder = builder();
        apply("api.url", Function.identity(), builder::apiUrl);
        apply("auth.key", Function.identity(), builder::apiKey);
        apply("connection.timeout", Integer::valueOf, builder::connectionTimeout);
        apply("socket.timeout", Integer::valueOf, builder::socketTimeout);
        apply("max.requests.per.second", Integer::valueOf, builder::maxRequestsPerSecond);
        apply("max.retries", Integer::valueOf, builder::maxRetries);
        apply("rate.limit.cooldown", Long::valueOf, builder::rateLimitCooldown);
        apply("retry.enabled", Boolean::valueOf, builder::enableRetry);
        apply("closed.thread.auto", Boolean::valueOf, builder::closedThreadAuto);
        apply("circuit.breaker.failure.threshold", Integer::valueOf, builder::circuitBreakerFailureThreshold);
        apply("circuit.breaker.reset.timeout", Long::valueOf, builder::circuitBreakerResetTimeout);
        return builder.build();
    }

    private static <T> void apply(String name, Function<String, T> parser, Consumer<T> setter) {
        String key = PROPERTY_PREFIX + name;
        String value = System.getProperty(key);
        if (value == null) {
            value = System.getenv(key.replace('.', '_').toUpperCase(Locale.ROOT));
        }
        if (value == null || value.isBlank()) {
            return;
        }
        T parsed;
        try {
            parsed = parser.apply(value.strip());
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("Invalid value for " + key + ": " + value, e);
        }
        setter.accept(parsed);
    }

    private static String requireHttpUrl(String url) {
        if (url == null) {
            throw new IllegalArgumentException("LibreTranslate API URL cannot be null or empty");
        }
        URI uri = URI.create(url);
        boolean http = "http".equalsIgnoreCase(uri.getScheme()) || "https".equalsIgnoreCase(uri.getScheme());
        if (!http || uri.getHost() == null) {
            throw new IllegalArgumentException("LibreTranslate API URL must be an absolute HTTP(S) URL: " + url);
        }
        return url;
    }

    /**
     * Returns the URL of the translate endpoint.
     *
     * @return the endpoint URL
     */
    public String getApiUrl() {
        return apiUrl;
    }

    /**
     * Returns the API key sent with every request.
     *
     * @return the API key, or {@code null} if none is configured
     */
    public String getApiKey() {
        return apiKey;
    }

    /**
     * Returns the connection timeout.
     *
     * @return the timeout in milliseconds
     */
    public int getConnectionTimeout() {
        return connectionTimeout;
    }

    /**
     * Returns the response timeout of a request.
     *
     * @return the timeout in milliseconds
     */
    public int getSocketTimeout() {
        return socketTimeout;
    }

    /**
     * Returns the maximum number of requests sent per second.
     *
     * @return the requests per second
     */
    public int getMaxRequestsPerSecond() {
        return maxRequestsPerSecond;
    }

    /**
     * Returns how many times a request failing with a transient error is retried.
     *
     * @return the number of retries
     */
    public int getMaxRetries() {
        return maxRetries;
    }

    /**
     * Returns how long requests are paused after the server answers HTTP 429.
     *
     * @return the pause in milliseconds
     */
    public long getRateLimitCooldown() {
        return rateLimitCooldown;
    }

    /**
     * Tells whether transient failures are retried.
     *
     * @return {@code true} if retries are enabled
     */
    public boolean isRetryEnabled() {
        return retryEnabled;
    }

    /**
     * Returns the strategy computing the delay between retries.
     *
     * @return the retry strategy
     */
    public RetryStrategy getRetryStrategy() {
        return retryStrategy;
    }

    /**
     * Tells whether the client is closed automatically when the JVM shuts down.
     *
     * @return {@code true} if the client is closed on JVM shutdown
     */
    public boolean isClosedThreadAuto() {
        return closedThreadAuto;
    }

    /**
     * Returns how many consecutive failed requests open the circuit breaker.
     *
     * @return the failure threshold
     */
    public int getCircuitBreakerFailureThreshold() {
        return circuitBreakerFailureThreshold;
    }

    /**
     * Returns how long the circuit breaker rejects requests before trying the server again.
     *
     * @return the timeout in milliseconds
     */
    public long getCircuitBreakerResetTimeout() {
        return circuitBreakerResetTimeout;
    }
}
