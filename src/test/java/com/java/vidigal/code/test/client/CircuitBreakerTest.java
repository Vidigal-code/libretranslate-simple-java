package com.java.vidigal.code.test.client;

import com.java.vidigal.code.client.CircuitBreaker;
import com.java.vidigal.code.client.CircuitBreaker.State;
import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CircuitBreakerTest {

    private static final Duration NEVER = Duration.ofHours(1);

    @Test
    void shouldStartClosed() {
        CircuitBreaker breaker = new CircuitBreaker(2, NEVER);

        assertFalse(breaker.isOpen());
        assertEquals(State.CLOSED, breaker.getState());
    }

    @Test
    void shouldOpenWhenFailureThresholdIsReached() {
        CircuitBreaker breaker = new CircuitBreaker(2, NEVER);

        breaker.recordFailure();
        assertFalse(breaker.isOpen(), "One failure is below the threshold");
        breaker.recordFailure();

        assertTrue(breaker.isOpen());
    }

    @Test
    void shouldCountOnlyConsecutiveFailures() {
        CircuitBreaker breaker = new CircuitBreaker(2, NEVER);

        breaker.recordFailure();
        breaker.recordSuccess();
        breaker.recordFailure();

        assertFalse(breaker.isOpen());
    }

    @Test
    void shouldBecomeHalfOpenAfterResetTimeout() {
        CircuitBreaker breaker = new CircuitBreaker(1, Duration.ZERO);
        breaker.recordFailure();
        assertEquals(State.OPEN, breaker.getState());

        assertFalse(breaker.isOpen(), "Requests are allowed again once the timeout elapsed");
        assertEquals(State.HALF_OPEN, breaker.getState());
    }

    @Test
    void shouldCloseAfterSuccessfulTrialRequest() {
        CircuitBreaker breaker = halfOpenBreaker();

        breaker.recordSuccess();

        assertEquals(State.CLOSED, breaker.getState());
    }

    @Test
    void shouldReopenAfterFailedTrialRequest() {
        CircuitBreaker breaker = halfOpenBreaker();

        breaker.recordFailure();

        assertEquals(State.OPEN, breaker.getState());
    }

    @Test
    void shouldStayOpenWhenFailuresKeepComing() {
        CircuitBreaker breaker = new CircuitBreaker(1, NEVER);

        breaker.recordFailure();
        breaker.recordFailure();

        assertTrue(breaker.isOpen());
    }

    @Test
    void shouldRejectInvalidArguments() {
        assertThrows(IllegalArgumentException.class, () -> new CircuitBreaker(0, NEVER));
        assertThrows(IllegalArgumentException.class, () -> new CircuitBreaker(1, null));
        Duration negative = Duration.ofMillis(-1);
        assertThrows(IllegalArgumentException.class, () -> new CircuitBreaker(1, negative));
    }

    private static CircuitBreaker halfOpenBreaker() {
        CircuitBreaker breaker = new CircuitBreaker(5, Duration.ZERO);
        for (int i = 0; i < 5; i++) {
            breaker.recordFailure();
        }
        assertFalse(breaker.isOpen());
        assertEquals(State.HALF_OPEN, breaker.getState());
        return breaker;
    }
}
