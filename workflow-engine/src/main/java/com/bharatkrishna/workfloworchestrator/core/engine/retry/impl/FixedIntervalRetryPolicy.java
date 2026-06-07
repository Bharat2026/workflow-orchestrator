package com.bharatkrishna.workfloworchestrator.core.engine.retry.impl;

import com.bharatkrishna.workfloworchestrator.core.engine.retry.RetryPolicy;

import java.time.Duration;
import java.util.List;

/**
 * Retries for a fixed number of times with a constant delay.
 */
public class FixedIntervalRetryPolicy implements RetryPolicy {

    private final int maxAttempts;
    private final Duration delay;
    private final List<String> retryableErrors;

    public FixedIntervalRetryPolicy(int maxAttempts, Duration delay) {
        this(maxAttempts, delay, List.of());
    }

    public FixedIntervalRetryPolicy(int maxAttempts, Duration delay, List<String> retryableErrors) {
        this.maxAttempts = maxAttempts;
        this.delay = delay;
        this.retryableErrors = retryableErrors;
    }

    @Override
    public boolean shouldRetry(int attemptCount, Throwable lastError) {
        if (attemptCount >= maxAttempts) {
            return false;
        }
        
        // If no specific errors defined, retry all
        if (retryableErrors.isEmpty()) {
            return true;
        }

        if (lastError == null) {
            return false;
        }

        String msg = lastError.getMessage();
        String className = lastError.getClass().getName();

        // Check if last error matches any retryable pattern (message contains or class name equals)
        return retryableErrors.stream().anyMatch(err -> 
            (msg != null && msg.contains(err)) || className.equals(err)
        );
    }

    @Override
    public Duration getNextRetryDelay(int attemptCount) {
        return delay;
    }
}
