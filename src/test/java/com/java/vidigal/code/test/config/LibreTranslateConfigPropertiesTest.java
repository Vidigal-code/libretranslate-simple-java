package com.java.vidigal.code.test.config;

import com.java.vidigal.code.utilities.config.LibreTranslateConfig;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Tests {@link LibreTranslateConfig#fromProperties()} through system properties.
 */
class LibreTranslateConfigPropertiesTest {

    private static final String API_URL = "https://libretranslate.example/translate";

    private final List<String> definedProperties = new ArrayList<>();

    private void setProperty(String name, String value) {
        System.setProperty("libretranslate." + name, value);
        definedProperties.add("libretranslate." + name);
    }

    @AfterEach
    void clearProperties() {
        definedProperties.forEach(System::clearProperty);
    }

    @Test
    void shouldLoadEverySettingFromSystemProperties() {
        setProperty("api.url", API_URL);
        setProperty("auth.key", "secret-key");
        setProperty("connection.timeout", "1000");
        setProperty("socket.timeout", "2000");
        setProperty("max.requests.per.second", "20");
        setProperty("max.retries", "1");
        setProperty("rate.limit.cooldown", "3000");
        setProperty("retry.enabled", "false");
        setProperty("closed.thread.auto", "true");
        setProperty("circuit.breaker.failure.threshold", "7");
        setProperty("circuit.breaker.reset.timeout", " 8000 ");

        LibreTranslateConfig config = LibreTranslateConfig.fromProperties();

        assertEquals(API_URL, config.getApiUrl());
        assertEquals("secret-key", config.getApiKey());
        assertEquals(1_000, config.getConnectionTimeout());
        assertEquals(2_000, config.getSocketTimeout());
        assertEquals(20, config.getMaxRequestsPerSecond());
        assertEquals(1, config.getMaxRetries());
        assertEquals(3_000, config.getRateLimitCooldown());
        assertFalse(config.isRetryEnabled());
        assertTrue(config.isClosedThreadAuto());
        assertEquals(7, config.getCircuitBreakerFailureThreshold());
        assertEquals(8_000, config.getCircuitBreakerResetTimeout());
    }

    @Test
    void shouldKeepDefaultsForUndefinedOrBlankSettings() {
        setProperty("api.url", API_URL);
        setProperty("auth.key", " ");

        LibreTranslateConfig config = LibreTranslateConfig.fromProperties();

        assertNull(config.getApiKey());
        assertEquals(3, config.getMaxRetries());
    }

    @Test
    void shouldNameThePropertyHoldingAnInvalidNumber() {
        setProperty("api.url", API_URL);
        setProperty("max.retries", "many");

        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                LibreTranslateConfig::fromProperties);

        assertEquals("Invalid value for libretranslate.max.retries: many", exception.getMessage());
    }

    @Test
    void shouldRejectValuesOutOfRange() {
        setProperty("api.url", API_URL);
        setProperty("max.retries", "99");

        assertThrows(IllegalArgumentException.class, LibreTranslateConfig::fromProperties);
    }
}
