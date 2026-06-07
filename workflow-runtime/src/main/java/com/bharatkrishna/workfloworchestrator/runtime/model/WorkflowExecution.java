package com.bharatkrishna.workfloworchestrator.runtime.model;

import com.bharatkrishna.workfloworchestrator.core.model.enums.WorkflowStatus;
import com.bharatkrishna.workfloworchestrator.core.model.enums.ExecutionStatus;
import com.bharatkrishna.workfloworchestrator.core.context.ExecutionContext;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.Optional;

/**
 * Represents a single execution of a Workflow in V1.
 * This is the primary entity for tracking workflow progress and durability.
 */
public class WorkflowExecution implements ExecutionContext {

    private final String executionId;
    private final String workflowId;
    private final int version; // Added version field (workflow version)
    private final String idempotencyKey; // Idempotency key to prevent duplicate executions
    private long entityVersion; // Optimistic locking version
    private WorkflowStatus status;
    private String currentStepId; // Deprecated in V3, kept for backward compatibility if needed, or repurposed as "last active"
    private final List<String> activeStepIds = new ArrayList<>(); // V3: Track multiple concurrent steps
    private final Instant startedAt;
    private Instant completedAt;
    private String failureReason;
    private String lockedBy;
    private Instant lockExpiration;
    private final List<StepExecution> stepExecutions = new ArrayList<>();

    public WorkflowExecution(String workflowId, int version, String startStepId) {
        this(workflowId, version, startStepId, null);
    }

    public WorkflowExecution(String workflowId, int version, String startStepId, String idempotencyKey) {
        this.executionId = UUID.randomUUID().toString();
        this.workflowId = workflowId;
        this.version = version;
        this.currentStepId = startStepId;
        if (startStepId != null) {
            this.activeStepIds.add(startStepId);
        }
        this.idempotencyKey = idempotencyKey;
        this.status = WorkflowStatus.CREATED;
        this.startedAt = Instant.now();
        this.entityVersion = 0;
    }

    // Constructor for persistence/recovery
    public WorkflowExecution(String executionId, String workflowId, int version, WorkflowStatus status, 
                             String currentStepId, Instant startedAt, Instant completedAt, long entityVersion, String idempotencyKey, String failureReason) {
        this(executionId, workflowId, version, status, currentStepId, Collections.emptyList(), startedAt, completedAt, entityVersion, idempotencyKey, failureReason, null, null);
    }

    public WorkflowExecution(String executionId, String workflowId, int version, WorkflowStatus status, 
                             String currentStepId, Instant startedAt, Instant completedAt, long entityVersion, String idempotencyKey, String failureReason,
                             String lockedBy, Instant lockExpiration) {
        this(executionId, workflowId, version, status, currentStepId, Collections.emptyList(), startedAt, completedAt, entityVersion, idempotencyKey, failureReason, lockedBy, lockExpiration);
    }

    // Full constructor including activeStepIds
    public WorkflowExecution(String executionId, String workflowId, int version, WorkflowStatus status,
                             String currentStepId, List<String> activeStepIds, Instant startedAt, Instant completedAt, long entityVersion, String idempotencyKey, String failureReason,
                             String lockedBy, Instant lockExpiration) {
        this.executionId = executionId;
        this.workflowId = workflowId;
        this.version = version;
        this.status = status;
        this.currentStepId = currentStepId;
        if (activeStepIds != null && !activeStepIds.isEmpty()) {
            this.activeStepIds.addAll(activeStepIds);
        } else if (currentStepId != null) {
            // Fallback for V1 executions
            this.activeStepIds.add(currentStepId);
        }
        this.startedAt = startedAt;
        this.completedAt = completedAt;
        this.entityVersion = entityVersion;
        this.idempotencyKey = idempotencyKey;
        this.failureReason = failureReason;
        this.lockedBy = lockedBy;
        this.lockExpiration = lockExpiration;
    }

    public String getIdempotencyKey() {
        return idempotencyKey;
    }

    public long getEntityVersion() {
        return entityVersion;
    }

    public void setEntityVersion(long entityVersion) {
        this.entityVersion = entityVersion;
    }

    public String getExecutionId() {
        return executionId;
    }

    @Override
    public String getWorkflowId() {
        return workflowId;
    }

    public int getVersion() {
        return version;
    }

    public WorkflowStatus getStatus() {
        return status;
    }

    public void setStatus(WorkflowStatus newStatus) {
        if (!isValidTransition(this.status, newStatus)) {
            throw new IllegalStateException("Invalid state transition from " + this.status + " to " + newStatus);
        }
        this.status = newStatus;
        if (newStatus == WorkflowStatus.COMPLETED || newStatus == WorkflowStatus.FAILED || newStatus == WorkflowStatus.CANCELLED) {
            this.completedAt = Instant.now();
        }
    }

    private boolean isValidTransition(WorkflowStatus current, WorkflowStatus next) {
        if (current == next) return true; // No-op is valid
        if (current == null) return true; // Initial set is valid (though status is usually initialized in constructor)

        switch (current) {
            case CREATED:
                return next == WorkflowStatus.RUNNING || next == WorkflowStatus.IN_PROGRESS || next == WorkflowStatus.COMPLETED || next == WorkflowStatus.CANCELLED;
            case RUNNING:
                return next == WorkflowStatus.IN_PROGRESS || next == WorkflowStatus.PAUSED || next == WorkflowStatus.COMPLETED || next == WorkflowStatus.FAILED || next == WorkflowStatus.CANCELLED;
            case IN_PROGRESS:
                return next == WorkflowStatus.RUNNING || next == WorkflowStatus.PAUSED || next == WorkflowStatus.COMPLETED || next == WorkflowStatus.FAILED || next == WorkflowStatus.CANCELLED;
            case PAUSED:
                return next == WorkflowStatus.RUNNING || next == WorkflowStatus.IN_PROGRESS || next == WorkflowStatus.CANCELLED;
            case FAILED:
                // Allow transitioning from FAILED back to RUNNING for DLQ replay/recovery
                return next == WorkflowStatus.RUNNING || next == WorkflowStatus.IN_PROGRESS;
            case COMPLETED:
            case CANCELLED:
                return false; // Terminal states cannot transition
            default:
                return false;
        }
    }

    @Override
    public String getCurrentStepId() {
        return currentStepId;
    }

    public void setCurrentStepId(String currentStepId) {
        this.currentStepId = currentStepId;
        // Keep activeStepIds in sync for backward compatibility or simple workflows
        if (currentStepId != null) {
             if (!this.activeStepIds.contains(currentStepId)) {
                 // For V1 behavior, currentStepId implies it's the only active one?
                 // Or just one of them?
                 // Let's treat it as "set this as THE active step" for now to match V1 logic
                 this.activeStepIds.clear();
                 this.activeStepIds.add(currentStepId);
             }
        }
    }
    
    public List<String> getActiveStepIds() {
        return Collections.unmodifiableList(activeStepIds);
    }
    
    public void addActiveStepId(String stepId) {
        if (!this.activeStepIds.contains(stepId)) {
            this.activeStepIds.add(stepId);
        }
        // Update currentStepId to latest added for compatibility
        this.currentStepId = stepId;
    }
    
    public void removeActiveStepId(String stepId) {
        this.activeStepIds.remove(stepId);
        // Only update currentStepId if it matches the removed step and we have other active steps
        // If no active steps remain, we keep the last one as a record of "last processed step"
        if (this.currentStepId != null && this.currentStepId.equals(stepId) && !this.activeStepIds.isEmpty()) {
            this.currentStepId = this.activeStepIds.get(this.activeStepIds.size() - 1);
        }
    }

    public Instant getStartedAt() {
        return startedAt;
    }

    public Instant getCompletedAt() {
        return completedAt;
    }

    public void setCompletedAt(Instant completedAt) {
        this.completedAt = completedAt;
    }

    public String getFailureReason() {
        return failureReason;
    }

    public void setFailureReason(String failureReason) {
        this.failureReason = failureReason;
    }

    public String getLockedBy() {
        return lockedBy;
    }

    public void setLockedBy(String lockedBy) {
        this.lockedBy = lockedBy;
    }

    public Instant getLockExpiration() {
        return lockExpiration;
    }

    public void setLockExpiration(Instant lockExpiration) {
        this.lockExpiration = lockExpiration;
    }

    /**
     * Calculates the duration of the workflow execution.
     * @return The duration in milliseconds, or -1 if not started.
     */
    public long getDuration() {
        if (startedAt == null) {
            return -1;
        }
        Instant end = (completedAt != null) ? completedAt : Instant.now();
        return java.time.Duration.between(startedAt, end).toMillis();
    }

    public List<StepExecution> getStepExecutions() {
        return Collections.unmodifiableList(stepExecutions);
    }

    public void setStepExecutions(List<StepExecution> stepExecutions) {
        this.stepExecutions.clear();
        if (stepExecutions != null) {
            this.stepExecutions.addAll(stepExecutions);
        }
    }

    public void addStepExecution(StepExecution stepExecution) {
        this.stepExecutions.add(stepExecution);
    }

    @Override
    public ExecutionStatus getStepStatus(String stepId) {
        return findStepExecution(stepId)
                .map(StepExecution::getStatus)
                .orElse(null);
    }

    @Override
    public Map<String, Object> getStepOutput(String stepId) {
        return findStepExecution(stepId)
                .map(StepExecution::getOutput)
                .orElse(Collections.emptyMap());
    }

    private Optional<StepExecution> findStepExecution(String stepId) {
        // Iterate in reverse to find latest execution of the step?
        // Or assume unique stepId in list? Retry creates multiple entries?
        // Usually we want the *latest* attempt.
        for (int i = stepExecutions.size() - 1; i >= 0; i--) {
            StepExecution step = stepExecutions.get(i);
            if (step.getStepId().equals(stepId)) {
                return Optional.of(step);
            }
        }
        return Optional.empty();
    }
}
