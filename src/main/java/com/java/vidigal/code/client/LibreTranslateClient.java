package com.java.vidigal.code.client;

import com.java.vidigal.code.exception.LibreTranslateException;
import com.java.vidigal.code.request.TranslationRequest;
import com.java.vidigal.code.request.TranslationResponse;

import java.util.concurrent.CompletableFuture;

/**
 * Client of the LibreTranslate translation API.
 * <pre>{@code
 * try (LibreTranslateClient client = new LibreTranslateClientImpl(config)) {
 *     TranslationRequest request = new TranslationRequest(List.of("Hello"), "es", "en");
 *     TranslationResponse response = client.translate(request);
 *     System.out.println(response.translations().getFirst().text());
 * }
 * }</pre>
 *
 * @author Vidigal
 * @see TranslationRequest
 * @see TranslationResponse
 */
public interface LibreTranslateClient extends AutoCloseable {

    /**
     * Translates the texts of the request, blocking until the server answers.
     *
     * @param request the translation request
     * @return the translations, in the order of the requested texts
     * @throws LibreTranslateException if the request fails, the server rejects it or the service
     *                                 is temporarily unavailable
     * @throws NullPointerException    if {@code request} is null
     */
    TranslationResponse translate(TranslationRequest request) throws LibreTranslateException;

    /**
     * Translates the texts of the request without blocking the caller.
     *
     * @param request the translation request
     * @return a future completing with the translations, or failing with a
     *         {@link LibreTranslateException} as cause
     * @throws NullPointerException if {@code request} is null
     */
    CompletableFuture<TranslationResponse> translateAsync(TranslationRequest request);

    /**
     * Releases the resources held by the client, waiting for pending asynchronous translations.
     * Calling it more than once has no effect.
     */
    @Override
    void close();
}
