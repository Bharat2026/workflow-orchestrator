package com.bharatkrishna.workfloworchestrator.core.model;

// import com.bharatkrishna.workfloworchestrator.core.model.StepExecutionLog;
import com.bharatkrishna.workfloworchestrator.core.model.enums.WorkflowStatus;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

/**
 * Represents a single execution of a Workflow.
 */
public class WorkflowInstance {

    private final String instanceId;       // Unique ID for this run
    private final String workflowId;       // Links to Workflow definition
    private WorkflowStatus status;
    private String currentStepId;          // Tracks which step is active
    private Instant startedAt;
    private Instant completedAt;
    private final List<StepExecutionLog> stepLogs = new ArrayList<>();

    public WorkflowInstance(String workflowId, String startStepId) {
        this.instanceId = UUID.randomUUID().toString();
        this.workflowId = workflowId;
        this.currentStepId = startStepId;
        this.status = WorkflowStatus.CREATED;
        this.startedAt = Instant.now();
    }

    // Getters
    public String getInstanceId() {
        return instanceId;
    }

    public String getWorkflowId() {
        return workflowId;
    }

    public WorkflowStatus getStatus() {
        return status;
    }

    public String getCurrentStepId() {
        return currentStepId;
    }

    public Instant getStartedAt() {
        return startedAt;
    }

    public Instant getCompletedAt() {
        return completedAt;
    }

    public List<StepExecutionLog> getStepLogs() {
        return Collections.unmodifiableList(stepLogs);
    }

    public void addStepLog(StepExecutionLog log) {
        if (log != null) {
            this.stepLogs.add(log);
        }
    }

    // Setters / State transitions
    public void setStatus(WorkflowStatus status) {
        this.status = status;
        if (status == WorkflowStatus.COMPLETED || status == WorkflowStatus.FAILED) {
            this.completedAt = Instant.now();
        }
    }

    public void setCurrentStepId(String currentStepId) {
        this.currentStepId = currentStepId;
    }
}
