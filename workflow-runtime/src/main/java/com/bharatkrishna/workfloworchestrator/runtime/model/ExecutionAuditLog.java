package com.bharatkrishna.workfloworchestrator.runtime.model;

import java.time.Instant;

/**
 * Represents an audit log entry for a workflow or step execution event.
 */
public class ExecutionAuditLog {

    private final Long id;
    private final String executionId;
    private final String stepId;
    private final String eventType;
    private final String eventData;
    private final Instant timestamp;

    public ExecutionAuditLog(Long id, String executionId, String stepId, String eventType, String eventData, Instant timestamp) {
        this.id = id;
        this.executionId = executionId;
        this.stepId = stepId;
        this.eventType = eventType;
        this.eventData = eventData;
        this.timestamp = timestamp;
    }

    public ExecutionAuditLog(String executionId, String stepId, String eventType, String eventData) {
        this(null, executionId, stepId, eventType, eventData, Instant.now());
    }

    public Long getId() {
        return id;
    }

    public String getExecutionId() {
        return executionId;
    }

    public String getStepId() {
        return stepId;
    }

    public String getEventType() {
        return eventType;
    }

    public String getEventData() {
        return eventData;
    }

    public Instant getTimestamp() {
        return timestamp;
    }
}
