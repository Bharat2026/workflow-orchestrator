package com.bharatkrishna.workfloworchestrator.core.engine.retry;

import java.time.Duration;

/**
 * Defines the strategy for retrying failed steps.
 */
public interface RetryPolicy {
    
    /**
     * Determines if a retry should be attempted.
     * @param attemptCount Number of attempts already made (starting from 1)
     * @param lastError The last error encountered
     * @return true if retry should be attempted, false otherwise
     */
    boolean shouldRetry(int attemptCount, Throwable lastError);

    /**
     * Calculates the delay before the next retry.
     * @param attemptCount Number of attempts already made
     * @return Duration to wait before next retry
     */
    Duration getNextRetryDelay(int attemptCount);
}
