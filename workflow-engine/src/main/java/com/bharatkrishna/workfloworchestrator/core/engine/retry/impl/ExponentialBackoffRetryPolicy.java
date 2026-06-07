package com.bharatkrishna.workfloworchestrator.core.engine.retry.impl;

import com.bharatkrishna.workfloworchestrator.core.engine.retry.RetryPolicy;

import java.time.Duration;
import java.util.List;

public class ExponentialBackoffRetryPolicy implements RetryPolicy {

    private final int maxAttempts;
    private final Duration initialInterval;
    private final Duration maxInterval;
    private final double multiplier;
    private final List<String> retryableErrors;

    public ExponentialBackoffRetryPolicy(int maxAttempts, Duration initialInterval, Duration maxInterval, double multiplier) {
        this(maxAttempts, initialInterval, maxInterval, multiplier, List.of());
    }

    public ExponentialBackoffRetryPolicy(int maxAttempts, Duration initialInterval, Duration maxInterval, double multiplier, List<String> retryableErrors) {
        this.maxAttempts = maxAttempts;
        this.initialInterval = initialInterval;
        this.maxInterval = maxInterval;
        this.multiplier = multiplier;
        this.retryableErrors = retryableErrors;
    }

    @Override
    public boolean shouldRetry(int attemptCount, Throwable lastError) {
        if (attemptCount >= maxAttempts) {
            return false;
        }
        if (retryableErrors.isEmpty()) {
            return true;
        }
        
        if (lastError == null) {
            return false;
        }

        String msg = lastError.getMessage();
        String className = lastError.getClass().getName();

        return retryableErrors.stream().anyMatch(err -> 
            (msg != null && msg.contains(err)) || className.equals(err)
        );
    }

    @Override
    public Duration getNextRetryDelay(int attemptCount) {
        // attemptCount is the number of attempts *after* the failure.
        // If we are asking for delay for the *next* attempt (which will be attemptCount + 1),
        // we should base it on the number of attempts *already made*.
        
        // Wait, the interface says:
        // @param attemptCount Number of attempts already made
        
        // So if attemptCount is 1 (first attempt failed), we want the delay for the 2nd attempt.
        // Delay = initial * multiplier^(attemptCount - 1)
        // attemptCount=1 -> power=0 -> delay=initial
        // attemptCount=2 -> power=1 -> delay=initial * multiplier
        
        double delayMillis = initialInterval.toMillis() * Math.pow(multiplier, attemptCount - 1);
        long cappedDelayMillis = Math.min((long) delayMillis, maxInterval.toMillis());
        return Duration.ofMillis(cappedDelayMillis);
    }
}
