package com.bharatkrishna.workfloworchestrator.properties;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.time.Duration;

@Component
@ConfigurationProperties(prefix = "workflow.worker")
public class WorkflowProperties {

    /**
     * How often the worker polls for new tasks.
     * Default: 100ms
     */
    private Duration pollInterval = Duration.ofMillis(100);

    /**
     * How long a lock is held by a worker before it expires.
     * Default: 5 minutes
     */
    private Duration lockDuration = Duration.ofMinutes(5);

    /**
     * Maximum time an execution can run before being timed out.
     * Default: 24 hours
     */
    private Duration executionTimeout = Duration.ofHours(24);

    /**
     * Number of threads in the worker pool.
     * Default: 10
     */
    private int threads = 10;

    public Duration getPollInterval() {
        return pollInterval;
    }

    public void setPollInterval(Duration pollInterval) {
        this.pollInterval = pollInterval;
    }

    public Duration getLockDuration() {
        return lockDuration;
    }

    public void setLockDuration(Duration lockDuration) {
        this.lockDuration = lockDuration;
    }

    public Duration getExecutionTimeout() {
        return executionTimeout;
    }

    public void setExecutionTimeout(Duration executionTimeout) {
        this.executionTimeout = executionTimeout;
    }

    public int getThreads() {
        return threads;
    }

    public void setThreads(int threads) {
        this.threads = threads;
    }

    /**
     * Default retry configuration for steps that don't specify their own.
     */
    private Retry retry = new Retry();

    public Retry getRetry() {
        return retry;
    }

    public void setRetry(Retry retry) {
        this.retry = retry;
    }

    public static class Retry {
        /**
         * Maximum number of retry attempts.
         * Default: 3
         */
        private int maxAttempts = 3;

        /**
         * Initial delay between retries.
         * Default: 2 seconds
         */
        private Duration initialInterval = Duration.ofSeconds(2);

        /**
         * Maximum delay between retries (for exponential backoff).
         * Default: 1 minute
         */
        private Duration maxInterval = Duration.ofMinutes(1);

        /**
         * Backoff multiplier for exponential backoff.
         * Default: 2.0
         */
        private double backoffMultiplier = 2.0;

        public int getMaxAttempts() {
            return maxAttempts;
        }

        public void setMaxAttempts(int maxAttempts) {
            this.maxAttempts = maxAttempts;
        }

        public Duration getInitialInterval() {
            return initialInterval;
        }

        public void setInitialInterval(Duration initialInterval) {
            this.initialInterval = initialInterval;
        }

        public Duration getMaxInterval() {
            return maxInterval;
        }

        public void setMaxInterval(Duration maxInterval) {
            this.maxInterval = maxInterval;
        }

        public double getBackoffMultiplier() {
            return backoffMultiplier;
        }

        public void setBackoffMultiplier(double backoffMultiplier) {
            this.backoffMultiplier = backoffMultiplier;
        }
    }
}
