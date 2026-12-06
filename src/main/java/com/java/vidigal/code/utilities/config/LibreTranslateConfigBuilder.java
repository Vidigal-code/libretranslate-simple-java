package com.java.vidigal.code.utilities.config;

/**
 * Fluent builder for {@link LibreTranslateConfig}. Every setter validates its argument.
 * <pre>{@code
 * LibreTranslateConfig config = LibreTranslateConfig.builder()
 *     .apiUrl("https://libretranslate.com/translate")
 *     .apiKey("your-api-key")
 *     .maxRetries(3)
 *     .build();
 * }</pre>
 *
 * @author Vidigal
 * @see LibreTranslateConfig
 */
public class LibreTranslateConfigBuilder {

    static final int MIN_CONNECTION_TIMEOUT = 100;
    static final int MAX_CONNECTION_TIMEOUT = 30_000;
    static final int MIN_SOCKET_TIMEOUT = 100;
    static final int MAX_SOCKET_TIMEOUT = 60_000;
    static final int MIN_REQUESTS_PER_SECOND = 1;
    static final int MAX_REQUESTS_PER_SECOND = 100;
    static final int MIN_RETRIES = 0;
    static final int MAX_RETRIES = 5;
    static final long MIN_COOLDOWN = 0;
    static final long MAX_COOLDOWN = 60_000;
    static final int MIN_FAILURE_THRESHOLD = 1;
    static final int MAX_FAILURE_THRESHOLD = 100;
    static final long MIN_RESET_TIMEOUT = 0;
    static final long MAX_RESET_TIMEOUT = 600_000;

    String apiUrl;
    String apiKey;
    int connectionTimeout = 5_000;
    int socketTimeout = 10_000;
    int maxRequestsPerSecond = 10;
    int maxRetries = 3;
    long rateLimitCooldown = 5_000;
    boolean retryEnabled = true;
    RetryStrategy retryStrategy = new ExponentialBackoffStrategy(1_000, 2.0, 30_000);
    boolean closedThreadAuto;
    int circuitBreakerFailureThreshold = 5;
    long circuitBreakerResetTimeout = 30_000;

    /**
     * Creates a builder with the default settings.
     */
    public LibreTranslateConfigBuilder() {
        // Defaults are set by the field initializers.
    }

    /**
     * Sets the URL of the translate endpoint (required).
     *
     * @param apiUrl the endpoint URL, e.g. {@code https://libretranslate.com/translate}
     * @return this builder
     * @throws IllegalArgumentException if {@code apiUrl} is null or blank
     */
    public LibreTranslateConfigBuilder apiUrl(String apiUrl) {
        this.apiUrl = requireText(apiUrl, "API URL");
        return this;
    }

    /**
     * Sets the API key sent with every request. Servers that do not require a key need none.
     *
     * @param apiKey the API key
     * @return this builder
     * @throws IllegalArgumentException if {@code apiKey} is null or blank
     */
    public LibreTranslateConfigBuilder apiKey(String apiKey) {
        this.apiKey = requireText(apiKey, "API key");
        return this;
    }

    /**
     * Sets how long to wait for a connection to be established (default 5,000 ms).
     *
     * @param connectionTimeout the timeout in milliseconds, between {@value #MIN_CONNECTION_TIMEOUT} and {@value #MAX_CONNECTION_TIMEOUT}
     * @return this builder
     * @throws IllegalArgumentException if the value is out of range
     */
    public LibreTranslateConfigBuilder connectionTimeout(int connectionTimeout) {
        this.connectionTimeout = (int) requireInRange("Connection timeout", connectionTimeout,
                MIN_CONNECTION_TIMEOUT, MAX_CONNECTION_TIMEOUT);
        return this;
    }

    /**
     * Sets how long to wait for the response of a request (default 10,000 ms).
     *
     * @param socketTimeout the timeout in milliseconds, between {@value #MIN_SOCKET_TIMEOUT} and {@value #MAX_SOCKET_TIMEOUT}
     * @return this builder
     * @throws IllegalArgumentException if the value is out of range
     */
    public LibreTranslateConfigBuilder socketTimeout(int socketTimeout) {
        this.socketTimeout = (int) requireInRange("Socket timeout", socketTimeout,
                MIN_SOCKET_TIMEOUT, MAX_SOCKET_TIMEOUT);
        return this;
    }

    /**
     * Sets the maximum number of requests sent per second (default 10).
     *
     * @param maxRequestsPerSecond the limit, between {@value #MIN_REQUESTS_PER_SECOND} and {@value #MAX_REQUESTS_PER_SECOND}
     * @return this builder
     * @throws IllegalArgumentException if the value is out of range
     */
    public LibreTranslateConfigBuilder maxRequestsPerSecond(int maxRequestsPerSecond) {
        this.maxRequestsPerSecond = (int) requireInRange("Max requests per second", maxRequestsPerSecond,
                MIN_REQUESTS_PER_SECOND, MAX_REQUESTS_PER_SECOND);
        return this;
    }

    /**
     * Sets how many times a request failing with a transient error is retried (default 3).
     *
     * @param maxRetries the number of retries, between {@value #MIN_RETRIES} and {@value #MAX_RETRIES}
     * @return this builder
     * @throws IllegalArgumentException if the value is out of range
     */
    public LibreTranslateConfigBuilder maxRetries(int maxRetries) {
        this.maxRetries = (int) requireInRange("Max retries", maxRetries, MIN_RETRIES, MAX_RETRIES);
        return this;
    }

    /**
     * Sets how long all requests are paused after the server answers HTTP 429 (default 5,000 ms).
     *
     * @param rateLimitCooldown the pause in milliseconds, between {@value #MIN_COOLDOWN} and {@value #MAX_COOLDOWN}
     * @return this builder
     * @throws IllegalArgumentException if the value is out of range
     */
    public LibreTranslateConfigBuilder rateLimitCooldown(long rateLimitCooldown) {
        this.rateLimitCooldown = requireInRange("Rate limit cooldown", rateLimitCooldown, MIN_COOLDOWN, MAX_COOLDOWN);
        return this;
    }

    /**
     * Enables or disables retries for transient failures (default enabled).
     *
     * @param retryEnabled {@code true} to retry transient failures
     * @return this builder
     */
    public LibreTranslateConfigBuilder enableRetry(boolean retryEnabled) {
        this.retryEnabled = retryEnabled;
        return this;
    }

    /**
     * Sets the strategy computing the delay between retries
     * (default: exponential backoff from 1 s, doubling, capped at 30 s).
     *
     * @param retryStrategy the retry strategy
     * @return this builder
     * @throws IllegalArgumentException if {@code retryStrategy} is null
     */
    public LibreTranslateConfigBuilder retryStrategy(RetryStrategy retryStrategy) {
        if (retryStrategy == null) {
            throw new IllegalArgumentException("Retry strategy cannot be null");
        }
        this.retryStrategy = retryStrategy;
        return this;
    }

    /**
     * Closes the client automatically when the JVM shuts down (default disabled).
     * <p>
     * Meant for standalone applications. In managed environments (Spring, Jakarta EE) close the
     * client through the container lifecycle instead.
     * </p>
     *
     * @param closedThreadAuto {@code true} to close the client on JVM shutdown
     * @return this builder
     */
    public LibreTranslateConfigBuilder closedThreadAuto(boolean closedThreadAuto) {
        this.closedThreadAuto = closedThreadAuto;
        return this;
    }

    /**
     * Sets how many consecutive failed requests open the circuit breaker (default 5).
     *
     * @param failureThreshold the threshold, between {@value #MIN_FAILURE_THRESHOLD} and {@value #MAX_FAILURE_THRESHOLD}
     * @return this builder
     * @throws IllegalArgumentException if the value is out of range
     */
    public LibreTranslateConfigBuilder circuitBreakerFailureThreshold(int failureThreshold) {
        this.circuitBreakerFailureThreshold = (int) requireInRange("Circuit breaker failure threshold",
                failureThreshold, MIN_FAILURE_THRESHOLD, MAX_FAILURE_THRESHOLD);
        return this;
    }

    /**
     * Sets how long the circuit breaker rejects requests before trying the server again (default 30,000 ms).
     *
     * @param resetTimeout the timeout in milliseconds, between {@value #MIN_RESET_TIMEOUT} and {@value #MAX_RESET_TIMEOUT}
     * @return this builder
     * @throws IllegalArgumentException if the value is out of range
     */
    public LibreTranslateConfigBuilder circuitBreakerResetTimeout(long resetTimeout) {
        this.circuitBreakerResetTimeout = requireInRange("Circuit breaker reset timeout", resetTimeout,
                MIN_RESET_TIMEOUT, MAX_RESET_TIMEOUT);
        return this;
    }

    /**
     * Builds the configuration. The builder can be reused afterwards.
     *
     * @return a new immutable {@link LibreTranslateConfig}
     * @throws IllegalArgumentException if the API URL is missing or is not an absolute HTTP(S) URL
     */
    public LibreTranslateConfig build() {
        return new LibreTranslateConfig(this);
    }

    private static String requireText(String value, String name) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(name + " cannot be null or blank");
        }
        return value.strip();
    }

    private static long requireInRange(String name, long value, long min, long max) {
        if (value < min || value > max) {
            throw new IllegalArgumentException("%s must be between %d and %d".formatted(name, min, max));
        }
        return value;
    }
}
