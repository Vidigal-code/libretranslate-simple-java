# LibreTranslate API Java Library - Version Simple

## Overview

Java library for fast and reliable integration with the [LibreTranslate translation API](https://libretranslate.com/). Includes synchronous/asynchronous translation, batch processing, language checks, rate limiting, retries and a circuit breaker. Built for scalability and ease of use (JDK 25+).

The library is organized into modular packages:

- `com.java.vidigal.code`: `LibreTranslatePlugin`, the facade and main entry point.
- `com.java.vidigal.code.builder`: Fluent builder for translation requests.
- `com.java.vidigal.code.client`: Client interface, HTTP implementation, circuit breaker and statistics.
- `com.java.vidigal.code.exception`: Exception hierarchy.
- `com.java.vidigal.code.language`: Language enum and registry.
- `com.java.vidigal.code.request`: Request and response records.
- `com.java.vidigal.code.utilities.config`: Configuration and retry strategies.
- `com.java.vidigal.code.utilities.ratelimit`: Token bucket rate limiter.

## Key Features

- **Synchronous and Asynchronous Translations**: Blocking calls or `CompletableFuture` running on virtual threads.
- **Batch Processing**: Translates up to 50 texts in a single API call.
- **Language Validation**: Validates source and target languages against a registry that can be loaded from the server (`GET /languages`). Codes are case-insensitive and sent as the server spells them (`PT-br` becomes `pt-BR`).
- **Rate Limiting**: Token bucket limiting requests per second, with a cooldown after the server answers HTTP 429.
- **Retry Mechanism**: Automatic retries for transient errors (I/O errors and HTTP 429, 500, 502, 503, 504) with configurable exponential backoff.
- **Circuit Breaker**: Stops calling an unhealthy server after consecutive failures and probes it again after a timeout.
- **Statistics**: Success/failure counters, average latency and failures per error type.
- **Clear Exception Handling**: `LibreTranslateException` for client errors and `LibreTranslateApiException` (with the HTTP status code) for errors returned by the API.

## Setup

### Prerequisites

- **Java 25 or later**.
- **Dependencies**: [Jackson 3](https://github.com/FasterXML/jackson) for JSON and [SLF4J 2](https://www.slf4j.org/) for logging. Add an SLF4J binding (Logback, `slf4j-simple`, ...) to your application to see the logs.

### Installation

Add the dependency to your `pom.xml`:

```xml
<dependency>
    <groupId>io.github.vidigal-code</groupId>
    <artifactId>libretranslate-simple-java</artifactId>
    <version>2.0.2</version>
</dependency>
```

Gradle: `implementation("io.github.vidigal-code:libretranslate-simple-java:2.0.2")`

### LibreTranslate server and API key

Use the hosted service at [libretranslate.com](https://libretranslate.com/) (requires an API key), any public mirror, or [your own instance](https://github.com/LibreTranslate/LibreTranslate). The library expects the URL of the **translate endpoint**, for example `https://libretranslate.com/translate` or `http://localhost:5000/translate`. The API key is optional: servers that do not require one need none.

Never hardcode the API key; load it from an environment variable or a secret manager.

## Usage

### Basic Translation

`LibreTranslatePlugin` is `AutoCloseable`; use try-with-resources or call `shutdown()` when you are done.

```java
try (LibreTranslatePlugin plugin = new LibreTranslatePlugin(
        "https://libretranslate.com/translate", System.getenv("LIBRETRANSLATE_AUTH_KEY"))) {
    String result = plugin.translateText("Hello, world!", "fr");        // source language detected by the server
    String fromEnglish = plugin.translateText("Hello, world!", "fr", "en");
    System.out.println(result); // Bonjour le monde !
} catch (LibreTranslateException e) {
    // LibreTranslateApiException (a subclass) carries the HTTP status code returned by the API
    e.printStackTrace();
}
```

For a server without API key: `new LibreTranslatePlugin("http://localhost:5000/translate")`.

### Asynchronous Translation

```java
try (LibreTranslatePlugin plugin = new LibreTranslatePlugin("http://localhost:5000/translate")) {
    plugin.translateTextAsync("Hello, world!", "fr")
            .thenAccept(System.out::println)
            .exceptionally(error -> {
                // error.getCause() is a LibreTranslateException
                System.err.println(error.getCause().getMessage());
                return null;
            })
            .join();
}
```

Invalid arguments (blank text, missing target language, oversized batch) throw `IllegalArgumentException` immediately; every other failure completes the future exceptionally.

### Batch Translation

```java
try (LibreTranslatePlugin plugin = new LibreTranslatePlugin("http://localhost:5000/translate")) {
    List<String> results = plugin.translateBatch(List.of("Hello", "World"), "es", "en");
    System.out.println(results); // [Hola, Mundo]
} catch (LibreTranslateException e) {
    e.printStackTrace();
}
```

### Custom Configuration

```java
LibreTranslateConfig config = LibreTranslateConfig.builder()
        .apiUrl("https://libretranslate.com/translate")
        .apiKey(System.getenv("LIBRETRANSLATE_AUTH_KEY"))
        .connectionTimeout(5_000)
        .socketTimeout(10_000)
        .maxRequestsPerSecond(10)
        .rateLimitCooldown(5_000)
        .enableRetry(true)
        .maxRetries(3)
        .retryStrategy(new ExponentialBackoffStrategy(1_000, 2.0, 30_000))
        .circuitBreakerFailureThreshold(5)
        .circuitBreakerResetTimeout(30_000)
        .build();

try (LibreTranslatePlugin plugin = new LibreTranslatePlugin(config)) {
    // ... use the plugin ...
}
```

`RetryStrategy` is a functional interface, so a custom strategy can be a lambda: `.retryStrategy(attempt -> 500L * attempt)`.

### Configuration via Properties/Environment Variables

```java
// Requires libretranslate.api.url (system property) or LIBRETRANSLATE_API_URL (environment variable)
LibreTranslateConfig config = LibreTranslateConfig.fromProperties();
```

```bash
export LIBRETRANSLATE_API_URL="https://libretranslate.com/translate"
export LIBRETRANSLATE_AUTH_KEY="your-api-key"
```

System properties use the prefix `libretranslate.` (e.g. `libretranslate.api.url`) and take precedence over environment variables, which use upper case and underscores (e.g. `LIBRETRANSLATE_API_URL`). Supported keys: `api.url`, `auth.key`, `connection.timeout`, `socket.timeout`, `max.requests.per.second`, `max.retries`, `rate.limit.cooldown`, `retry.enabled`, `closed.thread.auto`, `circuit.breaker.failure.threshold`, `circuit.breaker.reset.timeout`.

### Languages

The plugin validates languages against a `LanguageRegistry` preloaded with the `Language` enum. Load the languages actually installed on your server, or add codes manually:

```java
LanguageRegistry registry = plugin.getLanguageRegistry();
registry.fetchFromApi("https://libretranslate.com").join(); // true if the list was loaded
registry.addLanguage("tlh");
```

### Using the Client Directly

```java
try (LibreTranslateClientImpl client = new LibreTranslateClientImpl(config)) {
    TranslationRequest request = new TranslationRequestBuilder()
            .addText("Hello")
            .setTargetLang("es")
            .build();
    TranslationResponse response = client.translate(request);
    Translation translation = response.translations().getFirst();
    System.out.println(translation.text() + " (detected: " + translation.detectedSourceLanguage() + ")");

    ClientStats stats = client.getStats();
    System.out.println(stats.successCount() + " ok, " + stats.failureCount() + " failed");
}
```

A custom `java.net.http.HttpClient` (proxy, TLS, executor) can be supplied with `new LibreTranslateClientImpl(config, httpClient)`; it stays owned by the caller.

## Configuration Options

| Option                           | Description                                                    | Default                          |
|----------------------------------|----------------------------------------------------------------|----------------------------------|
| `apiUrl`                         | URL of the translate endpoint                                  | None (required)                  |
| `apiKey`                         | API key sent as `api_key`                                      | None (optional)                  |
| `connectionTimeout`              | HTTP connection timeout (ms), 100 - 30,000                     | 5000                             |
| `socketTimeout`                  | Response timeout of a request (ms), 100 - 60,000               | 10000                            |
| `maxRequestsPerSecond`           | Maximum requests per second, 1 - 100                           | 10                               |
| `rateLimitCooldown`              | Pause of all requests after an HTTP 429 (ms), 0 - 60,000       | 5000                             |
| `enableRetry`                    | Enable/disable retries for transient errors                    | true                             |
| `maxRetries`                     | Maximum retries for transient errors, 0 - 5                    | 3                                |
| `retryStrategy`                  | Delay between retries                                          | Exponential: 1 s, x2, max 30 s   |
| `circuitBreakerFailureThreshold` | Consecutive failures that open the circuit breaker, 1 - 100    | 5                                |
| `circuitBreakerResetTimeout`     | Time the circuit breaker stays open (ms), 0 - 600,000          | 30000                            |
| `closedThreadAuto`               | Close the client automatically on JVM shutdown                 | false                            |

**Warning**: Use `closedThreadAuto` only in standalone applications. In managed environments (e.g., Spring Boot, Jakarta EE) close the plugin through the container lifecycle instead.

## Testing

- **Unit tests** (no network required; HTTP is exercised against a local in-process server):
  ```bash
  mvn test
  ```

- **Integration tests** (call a real LibreTranslate server):
  ```bash
  export LIBRETRANSLATE_API_URL="http://localhost:5000/translate"
  export LIBRETRANSLATE_AUTH_KEY="your-api-key"   # only if the server requires a key
  mvn test -Pintegration-tests
  ```

`mvn verify` also writes the JaCoCo coverage report to `target/site/jacoco`.

## Releases

Releases are automated by the [`Release`](.github/workflows/release.yml) workflow. Every push to `main` that changes `src/` or `pom.xml` is tested, published to Maven Central and released on GitHub. When the version in `pom.xml` was already released, the patch number is incremented automatically; to release a new minor or major version, set it in `pom.xml`. Pull requests are only built and tested.

The workflow needs the repository secrets `CENTRAL_USERNAME` and `CENTRAL_PASSWORD` (a Central Portal user token) and `GPG_PRIVATE_KEY` (plus `GPG_PASSPHRASE` if the key has one).

## Upgrading from 1.0

- Java 25 and Jackson 3 (`tools.jackson`) are now required.
- `Translation`, `TranslationRequest` and `TranslationResponse` are records: use `text()`, `texts()`, `translations()`, ... instead of the former getters.
- Asynchronous methods no longer declare `LibreTranslateException`; unsupported languages complete the future exceptionally.
- API errors are thrown as `LibreTranslateApiException` instead of being wrapped in a generic `LibreTranslateException`.
- The constructors taking a Jackson `ObjectMapper` were removed; `LanguageRegistry.fetchFromApi` takes only the server URL.
- Removed options that had no effect: `cacheTtlMillis`, `cleanupIntervalMillis` and `trackInstances` (`closedThreadAuto` alone now registers the JVM shutdown hook).
- `Language.ALBANESE` was renamed to `Language.ALBANIAN`, and the enum now covers the languages currently offered by LibreTranslate.
- `rateLimitCooldown` now applies after the server answers HTTP 429; an exhausted token bucket only waits for the next token.

## Notes

- **Shutdown**: Always close the plugin (try-with-resources or `shutdown()`) to release its threads and HTTP connections.
- **Thread safety**: `LibreTranslatePlugin`, `LibreTranslateClientImpl` and `LanguageRegistry` are thread-safe and meant to be shared.

## Contributing

Contributions are welcome! Please submit issues or pull requests to the project repository. Ensure your code follows the existing style, includes tests, and updates documentation as needed.

## License

This library is licensed under the MIT License.
See the [LICENSE](https://github.com/Vidigal-code/libretranslate-simple-java/blob/main/License.mit) file for more details.

---

## Credits

- **Creator**: Kauan Vidigal
- **Translation API**: [LibreTranslate](https://www.libretranslate.com/)

## Links

- [LibreTranslate API Documentation](https://libretranslate.com/docs/)
- [LibreTranslate API GitHub](https://github.com/LibreTranslate/LibreTranslate)
