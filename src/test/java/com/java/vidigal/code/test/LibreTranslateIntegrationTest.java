package com.java.vidigal.code.test;

import com.java.vidigal.code.LibreTranslatePlugin;
import com.java.vidigal.code.exception.LibreTranslateException;
import com.java.vidigal.code.utilities.config.LibreTranslateConfig;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Calls a real LibreTranslate server. Run with {@code mvn test -Pintegration-tests} after setting
 * {@code LIBRETRANSLATE_API_URL} (and {@code LIBRETRANSLATE_AUTH_KEY} if the server requires a key).
 */
@Tag("integration")
@EnabledIfEnvironmentVariable(named = "LIBRETRANSLATE_API_URL", matches = ".+")
class LibreTranslateIntegrationTest {

    private static LibreTranslateConfig config;
    private static LibreTranslatePlugin plugin;

    @BeforeAll
    static void createPlugin() {
        config = LibreTranslateConfig.fromProperties();
        plugin = new LibreTranslatePlugin(config);
    }

    @AfterAll
    static void closePlugin() {
        plugin.close();
    }

    @Test
    void shouldTranslateText() throws LibreTranslateException {
        assertFalse(plugin.translateText("Hello, world!", "es", "en").isBlank());
    }

    @Test
    void shouldTranslateTextWithDetectedSourceLanguage() {
        assertFalse(plugin.translateTextAsync("Hello, world!", "es").join().isBlank());
    }

    @Test
    void shouldTranslateBatch() throws LibreTranslateException {
        assertEquals(2, plugin.translateBatch(List.of("Hello", "World"), "es", "en").size());
    }

    @Test
    void shouldFetchLanguages() {
        assertTrue(plugin.getLanguageRegistry().fetchFromApi(config.getApiUrl()).join());
    }
}
