package com.java.vidigal.code.exception;

import java.io.Serial;

/**
 * Raised when the LibreTranslate API answers with a non-successful HTTP status.
 */
public class LibreTranslateApiException extends LibreTranslateException {

    @Serial
    private static final long serialVersionUID = 1L;

    private final int statusCode;

    /**
     * Creates an exception for a failed API call.
     *
     * @param message    the detail message
     * @param statusCode the HTTP status code returned by the API
     */
    public LibreTranslateApiException(String message, int statusCode) {
        super(message);
        this.statusCode = statusCode;
    }

    /**
     * Returns the HTTP status code returned by the API.
     *
     * @return the HTTP status code
     */
    public int getStatusCode() {
        return statusCode;
    }
}
