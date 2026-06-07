/**
 * Execution log for observability & debugging.
 */
package com.bharatkrishna.workfloworchestrator.core.model;

import com.bharatkrishna.workfloworchestrator.core.model.enums.ExecutionStatus;

import java.time.Instant;

public class StepExecutionLog {

    private String instanceId;
    private String stepId;
    private ExecutionStatus status;
    private String message;
    private Instant timestamp;

    public StepExecutionLog(String instanceId,
                            String stepId,
                            ExecutionStatus status,
                            String message) {
        this.instanceId = instanceId;
        this.stepId = stepId;
        this.status = status;
        this.message = message;
        this.timestamp = Instant.now();
    }

    public String getInstanceId() { return instanceId; }
    public String getStepId() { return stepId; }
    public ExecutionStatus getStatus() { return status; }
    public String getMessage() { return message; }
    public Instant getTimestamp() { return timestamp; }
}
