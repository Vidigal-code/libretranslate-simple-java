package com.java.vidigal.code.client;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Duration;

/**
 * Thread-safe circuit breaker that stops calls to a failing service.
 * <p>
 * While {@link State#CLOSED} every request is allowed. After the configured number of consecutive
 * failures the breaker becomes {@link State#OPEN} and rejects requests. Once the reset timeout
 * elapses it becomes {@link State#HALF_OPEN} and lets requests through again: a success closes
 * the breaker, a failure reopens it.
 * </p>
 *
 * @author Vidigal
 */
public class CircuitBreaker {

    private static final Logger logger = LoggerFactory.getLogger(CircuitBreaker.class);

    private final int failureThreshold;
    private final long resetTimeoutNanos;

    private State state = State.CLOSED;
    private int consecutiveFailures;
    private long openedAtNanos;

    /**
     * Creates a closed circuit breaker.
     *
     * @param failureThreshold the number of consecutive failures that opens the breaker, must be positive
     * @param resetTimeout     how long the breaker stays open before allowing requests again, must not be negative
     * @throws IllegalArgumentException if a parameter is out of range
     */
    public CircuitBreaker(int failureThreshold, Duration resetTimeout) {
        if (failureThreshold <= 0) {
            throw new IllegalArgumentException("Failure threshold must be positive");
        }
        if (resetTimeout == null || resetTimeout.isNegative()) {
            throw new IllegalArgumentException("Reset timeout must not be null or negative");
        }
        this.failureThreshold = failureThreshold;
        this.resetTimeoutNanos = resetTimeout.toNanos();
    }

    /**
     * Tells whether requests must be rejected. An open breaker whose reset timeout has elapsed
     * becomes half-open and allows requests again.
     *
     * @return {@code true} if the breaker is open
     */
    public synchronized boolean isOpen() {
        if (state == State.OPEN && System.nanoTime() - openedAtNanos >= resetTimeoutNanos) {
            state = State.HALF_OPEN;
            logger.info("Circuit breaker half-open: allowing trial requests");
        }
        return state == State.OPEN;
    }

    /**
     * Records a successful request: the failure count is cleared and the breaker is closed.
     */
    public synchronized void recordSuccess() {
        if (state != State.CLOSED) {
            logger.info("Circuit breaker closed after a successful request");
        }
        state = State.CLOSED;
        consecutiveFailures = 0;
    }

    /**
     * Records a failed request. The breaker opens when the failure threshold is reached or when
     * a trial request fails while half-open.
     */
    public synchronized void recordFailure() {
        consecutiveFailures++;
        if (state == State.OPEN) {
            return;
        }
        if (state == State.HALF_OPEN || consecutiveFailures >= failureThreshold) {
            state = State.OPEN;
            openedAtNanos = System.nanoTime();
            logger.warn("Circuit breaker opened after {} consecutive failures", consecutiveFailures);
        }
    }

    /**
     * Returns the current state without triggering any transition.
     *
     * @return the current state
     */
    public synchronized State getState() {
        return state;
    }

    /**
     * Circuit breaker states.
     */
    public enum State {
        /** Requests are allowed. */
        CLOSED,
        /** Requests are rejected. */
        OPEN,
        /** Trial requests are allowed to check whether the service has recovered. */
        HALF_OPEN
    }
}
