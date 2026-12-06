package com.java.vidigal.code.test.ratelimit;

import com.java.vidigal.code.utilities.ratelimit.TokenBucketRateLimiter;
import com.java.vidigal.code.utilities.ratelimit.TokenBucketRateLimiter.RateLimiterStats;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

import java.time.Duration;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Timing assertions only check lower bounds, which hold regardless of how slow the machine is.
 */
@Timeout(10)
class TokenBucketRateLimiterTest {

    private static long elapsedMillisSince(long startNanos) {
        return Duration.ofNanos(System.nanoTime() - startNanos).toMillis();
    }

    @Test
    void shouldStartWithFullBucket() {
        TokenBucketRateLimiter rateLimiter = new TokenBucketRateLimiter(1, 0);

        RateLimiterStats stats = rateLimiter.getStats();

        assertEquals(1, stats.currentTokens());
        assertEquals(1, stats.capacity());
    }

    @Test
    void shouldAllowBurstUpToCapacityWithoutWaiting() {
        TokenBucketRateLimiter rateLimiter = new TokenBucketRateLimiter(1, 0);

        assertTrue(rateLimiter.tryAcquire());
        assertFalse(rateLimiter.tryAcquire(), "The bucket holds a single token");
    }

    @Test
    void shouldWaitForTheNextTokenWhenBucketIsEmpty() throws InterruptedException {
        TokenBucketRateLimiter rateLimiter = new TokenBucketRateLimiter(5, 0);
        long startNanos = System.nanoTime();

        for (int i = 0; i < 6; i++) {
            rateLimiter.acquire();
        }

        long elapsedMillis = elapsedMillisSince(startNanos);
        assertTrue(elapsedMillis >= 150, "The sixth token is refilled after 200 ms, took " + elapsedMillis + " ms");
    }

    @Test
    void shouldRefillOverTime() throws InterruptedException {
        TokenBucketRateLimiter rateLimiter = new TokenBucketRateLimiter(20, 0);
        while (rateLimiter.tryAcquire()) {
            // drain the bucket
        }

        rateLimiter.acquire();

        RateLimiterStats stats = rateLimiter.getStats();
        assertTrue(stats.refillCount() >= 1, "A token should be refilled every 50 ms");
        assertTrue(stats.currentTokens() <= stats.capacity());
    }

    @Test
    void shouldSuspendRefillDuringCooldown() throws InterruptedException {
        TokenBucketRateLimiter rateLimiter = new TokenBucketRateLimiter(100, 300);

        rateLimiter.cooldown();
        assertFalse(rateLimiter.tryAcquire(), "The bucket is emptied by the cooldown");
        long startNanos = System.nanoTime();
        rateLimiter.acquire();

        long elapsedMillis = elapsedMillisSince(startNanos);
        assertTrue(elapsedMillis >= 250, "Tokens come back after the cooldown, took " + elapsedMillis + " ms");
    }

    @Test
    void shouldApplyUpdatedRate() {
        TokenBucketRateLimiter rateLimiter = new TokenBucketRateLimiter(10, 0);

        rateLimiter.update(2, 0);

        RateLimiterStats stats = rateLimiter.getStats();
        assertEquals(2, stats.capacity());
        assertEquals(2, stats.currentTokens(), "Tokens above the new capacity are discarded");
    }

    @Test
    void shouldNeverExceedTheRateUnderConcurrency() throws Exception {
        int capacity = 50;
        int acquisitions = 60;
        TokenBucketRateLimiter rateLimiter = new TokenBucketRateLimiter(capacity, 0);
        AtomicInteger acquired = new AtomicInteger();
        long startNanos = System.nanoTime();

        try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
            Future<?>[] tasks = new Future<?>[acquisitions];
            for (int i = 0; i < acquisitions; i++) {
                tasks[i] = executor.submit(() -> {
                    rateLimiter.acquire();
                    return acquired.incrementAndGet();
                });
            }
            for (Future<?> task : tasks) {
                task.get();
            }
        }

        long elapsedMillis = elapsedMillisSince(startNanos);
        assertEquals(acquisitions, acquired.get());
        assertTrue(elapsedMillis >= 150, "Ten tokens beyond the burst need 200 ms, took " + elapsedMillis + " ms");
    }

    @Test
    void shouldStopWaitingWhenInterrupted() {
        TokenBucketRateLimiter rateLimiter = new TokenBucketRateLimiter(1, 0);
        Thread.currentThread().interrupt();

        assertThrows(InterruptedException.class, rateLimiter::acquire);
    }

    @Test
    void shouldRejectInvalidParameters() {
        TokenBucketRateLimiter rateLimiter = new TokenBucketRateLimiter(1, 0);

        IllegalArgumentException invalidRate = assertThrows(IllegalArgumentException.class,
                () -> new TokenBucketRateLimiter(0, 1_000));
        assertEquals("Max requests per second must be positive", invalidRate.getMessage());
        assertThrows(IllegalArgumentException.class, () -> new TokenBucketRateLimiter(1, -1));
        assertThrows(IllegalArgumentException.class, () -> rateLimiter.update(0, 0));
        assertThrows(IllegalArgumentException.class, () -> rateLimiter.update(1, -1));
    }
}
