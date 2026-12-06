package com.java.vidigal.code.test.config;

import com.java.vidigal.code.utilities.config.ExponentialBackoffStrategy;
import com.java.vidigal.code.utilities.config.LibreTranslateConfig;
import com.java.vidigal.code.utilities.config.LibreTranslateConfigBuilder;
import com.java.vidigal.code.utilities.config.RetryStrategy;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LibreTranslateConfigBuilderTest {

    private static final String API_URL = "https://libretranslate.example/translate";

    private static LibreTranslateConfigBuilder builder() {
        return LibreTranslateConfig.builder().apiUrl(API_URL);
    }

    @Test
    void shouldBuildConfigWithAllSettings() {
        RetryStrategy retryStrategy = attempt -> 42;

        LibreTranslateConfig config = new LibreTranslateConfigBuilder()
                .apiUrl(API_URL)
                .apiKey("your-api-key")
                .connectionTimeout(1_000)
                .socketTimeout(2_000)
                .maxRequestsPerSecond(20)
                .maxRetries(5)
                .rateLimitCooldown(3_000)
                .enableRetry(false)
                .retryStrategy(retryStrategy)
                .closedThreadAuto(true)
                .circuitBreakerFailureThreshold(7)
                .circuitBreakerResetTimeout(8_000)
                .build();

        assertEquals(API_URL, config.getApiUrl());
        assertEquals("your-api-key", config.getApiKey());
        assertEquals(1_000, config.getConnectionTimeout());
        assertEquals(2_000, config.getSocketTimeout());
        assertEquals(20, config.getMaxRequestsPerSecond());
        assertEquals(5, config.getMaxRetries());
        assertEquals(3_000, config.getRateLimitCooldown());
        assertFalse(config.isRetryEnabled());
        assertSame(retryStrategy, config.getRetryStrategy());
        assertTrue(config.isClosedThreadAuto());
        assertEquals(7, config.getCircuitBreakerFailureThreshold());
        assertEquals(8_000, config.getCircuitBreakerResetTimeout());
    }

    @Test
    void shouldUseDefaultValuesWhenNotSpecified() {
        LibreTranslateConfig config = builder().build();

        assertNull(config.getApiKey(), "The API key is optional");
        assertEquals(5_000, config.getConnectionTimeout());
        assertEquals(10_000, config.getSocketTimeout());
        assertEquals(10, config.getMaxRequestsPerSecond());
        assertEquals(3, config.getMaxRetries());
        assertEquals(5_000, config.getRateLimitCooldown());
        assertTrue(config.isRetryEnabled());
        assertInstanceOf(ExponentialBackoffStrategy.class, config.getRetryStrategy());
        assertFalse(config.isClosedThreadAuto());
        assertEquals(5, config.getCircuitBreakerFailureThreshold());
        assertEquals(30_000, config.getCircuitBreakerResetTimeout());
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = " ")
    void shouldRejectMissingApiUrl(String apiUrl) {
        LibreTranslateConfigBuilder builder = LibreTranslateConfig.builder();

        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class, () -> builder.apiUrl(apiUrl));

        assertEquals("API URL cannot be null or blank", exception.getMessage());
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = " ")
    void shouldRejectMissingApiKey(String apiKey) {
        LibreTranslateConfigBuilder builder = builder();

        assertThrows(IllegalArgumentException.class, () -> builder.apiKey(apiKey));
    }

    @Test
    void shouldRequireApiUrlToBuild() {
        LibreTranslateConfigBuilder builder = LibreTranslateConfig.builder();

        assertThrows(IllegalArgumentException.class, builder::build);
    }

    @ParameterizedTest
    @ValueSource(strings = {"libretranslate.example/translate", "ftp://libretranslate.example/translate", "http:///translate", "http://bad host"})
    void shouldRejectApiUrlThatIsNotAnHttpUrl(String apiUrl) {
        LibreTranslateConfigBuilder builder = LibreTranslateConfig.builder().apiUrl(apiUrl);

        assertThrows(IllegalArgumentException.class, builder::build);
    }

    @ParameterizedTest
    @ValueSource(ints = {99, 30_001})
    void shouldRejectConnectionTimeoutOutOfRange(int timeout) {
        LibreTranslateConfigBuilder builder = builder();

        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                () -> builder.connectionTimeout(timeout));

        assertEquals("Connection timeout must be between 100 and 30000", exception.getMessage());
    }

    @ParameterizedTest
    @ValueSource(ints = {99, 60_001})
    void shouldRejectSocketTimeoutOutOfRange(int timeout) {
        LibreTranslateConfigBuilder builder = builder();

        assertThrows(IllegalArgumentException.class, () -> builder.socketTimeout(timeout));
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 101})
    void shouldRejectMaxRequestsPerSecondOutOfRange(int maxRequestsPerSecond) {
        LibreTranslateConfigBuilder builder = builder();

        assertThrows(IllegalArgumentException.class, () -> builder.maxRequestsPerSecond(maxRequestsPerSecond));
    }

    @ParameterizedTest
    @ValueSource(ints = {-1, 6})
    void shouldRejectMaxRetriesOutOfRange(int maxRetries) {
        LibreTranslateConfigBuilder builder = builder();

        assertThrows(IllegalArgumentException.class, () -> builder.maxRetries(maxRetries));
    }

    @ParameterizedTest
    @ValueSource(longs = {-1, 60_001})
    void shouldRejectRateLimitCooldownOutOfRange(long cooldown) {
        LibreTranslateConfigBuilder builder = builder();

        assertThrows(IllegalArgumentException.class, () -> builder.rateLimitCooldown(cooldown));
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 101})
    void shouldRejectCircuitBreakerThresholdOutOfRange(int threshold) {
        LibreTranslateConfigBuilder builder = builder();

        assertThrows(IllegalArgumentException.class, () -> builder.circuitBreakerFailureThreshold(threshold));
    }

    @ParameterizedTest
    @ValueSource(longs = {-1, 600_001})
    void shouldRejectCircuitBreakerResetTimeoutOutOfRange(long resetTimeout) {
        LibreTranslateConfigBuilder builder = builder();

        assertThrows(IllegalArgumentException.class, () -> builder.circuitBreakerResetTimeout(resetTimeout));
    }

    @Test
    void shouldRejectNullRetryStrategy() {
        LibreTranslateConfigBuilder builder = builder();

        assertThrows(IllegalArgumentException.class, () -> builder.retryStrategy(null));
    }
}
