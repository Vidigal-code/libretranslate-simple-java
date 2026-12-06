package com.java.vidigal.code.utilities.config;

/**
 * Retry strategy whose delay grows exponentially with the attempt number:
 * {@code baseDelayMillis * multiplier^(attempt - 1)}, capped at {@code maxDelayMillis}.
 * <pre>{@code
 * RetryStrategy strategy = new ExponentialBackoffStrategy(100, 2.0, 10_000);
 * long delay = strategy.getNextDelay(3); // 400 ms
 * }</pre>
 *
 * @author Vidigal
 */
public class ExponentialBackoffStrategy implements RetryStrategy {

    private final long baseDelayMillis;
    private final double multiplier;
    private final long maxDelayMillis;

    /**
     * Creates the strategy.
     *
     * @param baseDelayMillis the delay of the first retry in milliseconds, must be positive
     * @param multiplier      the growth factor applied on each attempt, must be greater than 1.0
     * @param maxDelayMillis  the upper bound of the delay in milliseconds, at least {@code baseDelayMillis}
     * @throws IllegalArgumentException if any parameter is out of range
     */
    public ExponentialBackoffStrategy(long baseDelayMillis, double multiplier, long maxDelayMillis) {
        if (baseDelayMillis <= 0) {
            throw new IllegalArgumentException("Base delay must be positive");
        }
        if (multiplier <= 1.0) {
            throw new IllegalArgumentException("Multiplier must be greater than 1.0");
        }
        if (maxDelayMillis < baseDelayMillis) {
            throw new IllegalArgumentException("Maximum delay must be at least equal to base delay");
        }
        this.baseDelayMillis = baseDelayMillis;
        this.multiplier = multiplier;
        this.maxDelayMillis = maxDelayMillis;
    }

    /**
     * {@inheritDoc}
     *
     * @throws IllegalArgumentException if {@code attempt} is not positive
     */
    @Override
    public long getNextDelay(int attempt) {
        if (attempt <= 0) {
            throw new IllegalArgumentException("Attempt number must be positive");
        }
        double delay = baseDelayMillis * Math.pow(multiplier, attempt - 1.0);
        return (long) Math.min(delay, maxDelayMillis);
    }
}
