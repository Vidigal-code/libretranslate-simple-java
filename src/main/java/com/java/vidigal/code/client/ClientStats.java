package com.java.vidigal.code.client;

import java.util.Map;

/**
 * Snapshot of the activity of a {@link LibreTranslateClientImpl}.
 *
 * @param successCount         the number of translations that succeeded
 * @param failureCount         the number of translations that failed
 * @param averageLatencyMillis the average duration of a translation in milliseconds, retries included
 * @param errorCounts          the number of failures per error type (e.g. {@code HTTP_429}, {@code IOException})
 */
public record ClientStats(long successCount, long failureCount, double averageLatencyMillis,
                          Map<String, Long> errorCounts) {

    /**
     * Takes an immutable copy of the error counts.
     */
    public ClientStats {
        errorCounts = Map.copyOf(errorCounts);
    }
}
