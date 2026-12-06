package com.java.vidigal.code.utilities.config;

/**
 * Computes how long to wait before retrying a failed request.
 */
@FunctionalInterface
public interface RetryStrategy {

    /**
     * Calculates the delay before the next retry attempt.
     *
     * @param attempt the retry attempt number, starting at 1
     * @return the delay in milliseconds
     */
    long getNextDelay(int attempt);
}
