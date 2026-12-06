package com.java.vidigal.code.utilities.ratelimit;

import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.ReentrantLock;

/**
 * Thread-safe token bucket rate limiter.
 * <p>
 * The bucket holds at most {@code maxRequestsPerSecond} tokens and gains one token every
 * {@code 1 / maxRequestsPerSecond} seconds, so short bursts are allowed while the average rate
 * stays within the limit. {@link #cooldown()} empties the bucket and suspends refilling for the
 * configured period, which is how the client backs off after the server reports rate limiting.
 * </p>
 *
 * @author Vidigal
 */
public class TokenBucketRateLimiter {

    private static final long NANOS_PER_SECOND = TimeUnit.SECONDS.toNanos(1);

    private final ReentrantLock lock = new ReentrantLock();

    private long capacity;
    private long refillIntervalNanos;
    private long cooldownNanos;
    private long tokens;
    private long lastRefillNanos;
    private long refillCount;

    /**
     * Creates a rate limiter with a full bucket.
     *
     * @param maxRequestsPerSecond the maximum number of requests per second, must be positive
     * @param cooldownMillis       the pause applied by {@link #cooldown()} in milliseconds, must not be negative
     * @throws IllegalArgumentException if a parameter is out of range
     */
    public TokenBucketRateLimiter(long maxRequestsPerSecond, long cooldownMillis) {
        configure(maxRequestsPerSecond, cooldownMillis);
        this.tokens = maxRequestsPerSecond;
        this.lastRefillNanos = System.nanoTime();
    }

    /**
     * Changes the rate and the cooldown period.
     *
     * @param maxRequestsPerSecond the new maximum number of requests per second, must be positive
     * @param cooldownMillis       the new cooldown period in milliseconds, must not be negative
     * @throws IllegalArgumentException if a parameter is out of range
     */
    public void update(long maxRequestsPerSecond, long cooldownMillis) {
        lock.lock();
        try {
            configure(maxRequestsPerSecond, cooldownMillis);
            tokens = Math.min(tokens, capacity);
        } finally {
            lock.unlock();
        }
    }

    /**
     * Takes a token, waiting until one is available.
     *
     * @throws InterruptedException if the thread is interrupted while waiting
     */
    public void acquire() throws InterruptedException {
        if (Thread.interrupted()) {
            throw new InterruptedException();
        }
        long waitNanos = takeTokenOrGetWaitNanos();
        while (waitNanos > 0) {
            TimeUnit.NANOSECONDS.sleep(waitNanos);
            waitNanos = takeTokenOrGetWaitNanos();
        }
    }

    /**
     * Takes a token if one is available, without waiting.
     *
     * @return {@code true} if a token was taken
     */
    public boolean tryAcquire() {
        lock.lock();
        try {
            return takeToken();
        } finally {
            lock.unlock();
        }
    }

    /**
     * Empties the bucket and suspends refilling for the cooldown period.
     */
    public void cooldown() {
        lock.lock();
        try {
            tokens = 0;
            lastRefillNanos = System.nanoTime() + cooldownNanos;
        } finally {
            lock.unlock();
        }
    }

    /**
     * Returns a snapshot of the limiter state.
     *
     * @return the current statistics
     */
    public RateLimiterStats getStats() {
        lock.lock();
        try {
            refill();
            return new RateLimiterStats(tokens, capacity, refillCount);
        } finally {
            lock.unlock();
        }
    }

    private void configure(long maxRequestsPerSecond, long cooldownMillis) {
        if (maxRequestsPerSecond <= 0) {
            throw new IllegalArgumentException("Max requests per second must be positive");
        }
        if (cooldownMillis < 0) {
            throw new IllegalArgumentException("Cooldown period must be non-negative");
        }
        this.capacity = maxRequestsPerSecond;
        this.refillIntervalNanos = Math.max(1, NANOS_PER_SECOND / maxRequestsPerSecond);
        this.cooldownNanos = TimeUnit.MILLISECONDS.toNanos(cooldownMillis);
    }

    private boolean takeToken() {
        refill();
        if (tokens == 0) {
            return false;
        }
        tokens--;
        return true;
    }

    private void refill() {
        long now = System.nanoTime();
        long newTokens = (now - lastRefillNanos) / refillIntervalNanos;
        if (newTokens <= 0) {
            return;
        }
        if (tokens + newTokens >= capacity) {
            tokens = capacity;
            lastRefillNanos = now;
        } else {
            tokens += newTokens;
            lastRefillNanos += newTokens * refillIntervalNanos;
        }
        refillCount++;
    }

    /**
     * Takes a token if one is available.
     *
     * @return 0 if a token was taken, otherwise the time to wait for the next token in nanoseconds
     */
    private long takeTokenOrGetWaitNanos() {
        lock.lock();
        try {
            if (takeToken()) {
                return 0;
            }
            return Math.max(1, lastRefillNanos + refillIntervalNanos - System.nanoTime());
        } finally {
            lock.unlock();
        }
    }

    /**
     * Snapshot of the rate limiter state.
     *
     * @param currentTokens the number of tokens available
     * @param capacity      the maximum number of tokens the bucket holds
     * @param refillCount   how many times tokens were added to the bucket
     */
    public record RateLimiterStats(long currentTokens, long capacity, long refillCount) {
    }
}
