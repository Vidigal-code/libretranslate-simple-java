package com.java.vidigal.code.exception;

import java.io.Serial;

/**
 * Base exception for errors raised by the LibreTranslate client, such as network failures,
 * invalid responses or unsupported languages.
 */
public class LibreTranslateException extends Exception {

    @Serial
    private static final long serialVersionUID = 1L;

    /**
     * Creates an exception with the given message.
     *
     * @param message the detail message
     */
    public LibreTranslateException(String message) {
        super(message);
    }

    /**
     * Creates an exception with the given message and cause.
     *
     * @param message the detail message
     * @param cause   the underlying cause
     */
    public LibreTranslateException(String message, Throwable cause) {
        super(message, cause);
    }
}
