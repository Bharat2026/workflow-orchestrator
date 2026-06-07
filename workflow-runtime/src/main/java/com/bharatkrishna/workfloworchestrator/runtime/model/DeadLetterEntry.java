package com.bharatkrishna.workfloworchestrator.runtime.model;

import java.time.Instant;

/**
 * Represents a failed step execution stored in the Dead Letter Queue.
 */
public class DeadLetterEntry {
    private final String id;
    private final String executionId;
    private final String stepId;
    private final String errorMessage;
    private final String stackTrace;
    private final Instant createdAt;

    public DeadLetterEntry(String id, String executionId, String stepId, String errorMessage, String stackTrace, Instant createdAt) {
        this.id = id;
        this.executionId = executionId;
        this.stepId = stepId;
        this.errorMessage = errorMessage;
        this.stackTrace = stackTrace;
        this.createdAt = createdAt;
    }

    public String getId() {
        return id;
    }

    public String getExecutionId() {
        return executionId;
    }

    public String getStepId() {
        return stepId;
    }

    public String getErrorMessage() {
        return errorMessage;
    }

    public String getStackTrace() {
        return stackTrace;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
