package com.bharatkrishna.workfloworchestrator.core.model;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.List;

public class RetryConfig {
    private final int maxAttempts;
    private final BackoffType backoffType;
    private final long initialIntervalMillis;
    private final long maxIntervalSeconds;
    private final double backoffMultiplier;
    private final List<String> retryableExceptions;

    public enum BackoffType {
        FIXED, EXPONENTIAL
    }

    @JsonCreator
    public RetryConfig(
            @JsonProperty("maxAttempts") int maxAttempts,
            @JsonProperty("backoffType") BackoffType backoffType,
            @JsonProperty("initialIntervalSeconds") long initialIntervalSeconds,
            @JsonProperty("maxIntervalSeconds") long maxIntervalSeconds,
            @JsonProperty("backoffMultiplier") double backoffMultiplier,
            @JsonProperty("retryableExceptions") List<String> retryableExceptions) {
        this.maxAttempts = maxAttempts;
        this.backoffType = backoffType != null ? backoffType : BackoffType.FIXED;
        this.initialIntervalMillis = initialIntervalSeconds > 0 ? initialIntervalSeconds * 1000 : 1000;
        this.maxIntervalSeconds = maxIntervalSeconds > 0 ? maxIntervalSeconds : 60;
        this.backoffMultiplier = backoffMultiplier > 0 ? backoffMultiplier : 2.0;
        this.retryableExceptions = retryableExceptions != null ? retryableExceptions : List.of();
    }

    public RetryConfig(
            int maxAttempts,
            BackoffType backoffType,
            long initialIntervalMillis, // Changed to Millis for internal use
            long maxIntervalSeconds,
            double backoffMultiplier,
            List<String> retryableExceptions,
            boolean useMillis) {
        this.maxAttempts = maxAttempts;
        this.backoffType = backoffType != null ? backoffType : BackoffType.FIXED;
        this.initialIntervalMillis = initialIntervalMillis > 0 ? initialIntervalMillis : 100;
        this.maxIntervalSeconds = maxIntervalSeconds > 0 ? maxIntervalSeconds : 60;
        this.backoffMultiplier = backoffMultiplier > 0 ? backoffMultiplier : 2.0;
        this.retryableExceptions = retryableExceptions != null ? retryableExceptions : List.of();
    }

    public int getMaxAttempts() {
        return maxAttempts;
    }

    public BackoffType getBackoffType() {
        return backoffType;
    }

    public long getInitialIntervalSeconds() {
        return initialIntervalMillis / 1000;
    }

    public long getInitialIntervalMillis() {
        return initialIntervalMillis;
    }

    public long getMaxIntervalSeconds() {
        return maxIntervalSeconds;
    }

    public double getBackoffMultiplier() {
        return backoffMultiplier;
    }

    public List<String> getRetryableExceptions() {
        return retryableExceptions;
    }
}
