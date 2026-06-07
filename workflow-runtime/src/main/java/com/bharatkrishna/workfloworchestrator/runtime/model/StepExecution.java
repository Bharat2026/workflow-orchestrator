package com.bharatkrishna.workfloworchestrator.runtime.model;

import com.bharatkrishna.workfloworchestrator.core.model.enums.ExecutionStatus;

import java.time.Instant;
import java.util.HashMap;
import java.util.Map;

/**
 * Represents the execution of a single step within a workflow.
 * Part of the V1 state model for durability and retries.
 */
public class StepExecution {

    private final String stepId;
    private final String executionId;
    private ExecutionStatus status;
    private int attemptCount;
    private String lastError;
    private Instant retryAt;
    private final Instant startedAt;
    private Instant completedAt;
    private Map<String, Object> output = new HashMap<>();

    public StepExecution(String stepId, String executionId) {
        this.stepId = stepId;
        this.executionId = executionId;
        this.status = ExecutionStatus.PENDING;
        this.attemptCount = 0;
        this.startedAt = Instant.now();
    }

    // Constructor for persistence/recovery
    public StepExecution(String stepId, String executionId, ExecutionStatus status, 
                         int attemptCount, String lastError, Instant startedAt, Instant completedAt, Map<String, Object> output) {
        this.stepId = stepId;
        this.executionId = executionId;
        this.status = status;
        this.attemptCount = attemptCount;
        this.lastError = lastError;
        this.startedAt = startedAt;
        this.completedAt = completedAt;
        if (output != null) {
            this.output = output;
        }
    }

    public String getStepId() {
        return stepId;
    }

    public String getExecutionId() {
        return executionId;
    }

    public ExecutionStatus getStatus() {
        return status;
    }

    public void setStatus(ExecutionStatus status) {
        this.status = status;
        if (status == ExecutionStatus.COMPLETED || status == ExecutionStatus.FAILED) {
            this.completedAt = Instant.now();
        }
    }

    public int getAttemptCount() {
        return attemptCount;
    }

    public void incrementAttemptCount() {
        this.attemptCount++;
    }

    public void resetAttemptCount() {
        this.attemptCount = 0;
    }

    public String getLastError() { return lastError; }
    public void setLastError(String lastError) { this.lastError = lastError; }

    public Instant getRetryAt() { return retryAt; }
    public void setRetryAt(Instant retryAt) { this.retryAt = retryAt; }

    public Instant getStartedAt() { return startedAt; }

    public Instant getCompletedAt() {
        return completedAt;
    }

    public void setCompletedAt(Instant completedAt) {
        this.completedAt = completedAt;
    }

    public Map<String, Object> getOutput() {
        return output;
    }

    public void setOutput(Map<String, Object> output) {
        this.output = output;
    }
}
