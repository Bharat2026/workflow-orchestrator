package com.bharatkrishna.workfloworchestrator.runtime.model;

import java.time.Instant;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

/**
 * Represents the formal Execution Context for a workflow execution.
 * 
 * The ExecutionContext is the centralized repository for:
 * - Workflow-level state (mutable, shared across all steps)
 * - Step results (read-only, captured from each completed step)
 * - Execution timestamps (when each step completed)
 * - Version tracking (for optimistic locking and concurrency control)
 * 
 * This is the foundation for:
 * - Data flow between steps in DAG workflows
 * - Conditional branching logic (Phase 3)
 * - Event-driven workflows with payloads (Phase 4)
 * - Future advanced features
 * 
 * **Design Note**: Context is workflow-level only. Step results are stored separately
 * in the stepResults map, reducing complexity vs. hierarchical step contexts.
 * 
 * **Constraints**:
 * - Max 10MB per execution (prevents memory bloat)
 * - Versioned for optimistic locking (prevents lost updates under concurrent access)
 * - stepResults are logically immutable (defensive copy returned)
 * - state is mutable (steps can update shared state)
 * 
 * @see com.bharatkrishna.workfloworchestrator.runtime.model.WorkflowExecution
 * @see com.bharatkrishna.workfloworchestrator.runtime.model.StepExecution
 */
public class ExecutionContext {

    private static final long MAX_CONTEXT_SIZE_BYTES = 10 * 1024 * 1024; // 10MB limit

    private final String executionId;
    private final String workflowId;
    
    /** Shared workflow-level state (mutable). Steps can read/write values. */
    private final Map<String, Object> state;
    
    /** Step outputs mapped by stepId (logically immutable). Read-only to step logic. */
    private final Map<String, Object> stepResults;
    
    /** Timestamps tracking when each step completed (read-only). */
    private final Map<String, Instant> stepCompletedAt;
    
    /** Version counter for optimistic locking. Incremented on each save. */
    private long version;
    
    /** Timestamp when context was created. */
    private final Instant createdAt;
    
    /** Timestamp when context was last updated. */
    private Instant updatedAt;

    /**
     * Create a new ExecutionContext for a workflow execution.
     * 
     * @param executionId the workflow execution ID
     * @param workflowId the workflow definition ID
     */
    public ExecutionContext(String executionId, String workflowId) {
        this.executionId = executionId;
        this.workflowId = workflowId;
        this.state = new HashMap<>();
        this.stepResults = new HashMap<>();
        this.stepCompletedAt = new HashMap<>();
        this.version = 0;
        this.createdAt = Instant.now();
        this.updatedAt = this.createdAt;
    }

    /**
     * Create an ExecutionContext from persisted data (for recovery).
     */
    public ExecutionContext(String executionId, String workflowId, Map<String, Object> state,
                           Map<String, Object> stepResults, Map<String, Instant> stepCompletedAt,
                           long version, Instant createdAt, Instant updatedAt) {
        this.executionId = executionId;
        this.workflowId = workflowId;
        this.state = state != null ? new HashMap<>(state) : new HashMap<>();
        this.stepResults = stepResults != null ? new HashMap<>(stepResults) : new HashMap<>();
        this.stepCompletedAt = stepCompletedAt != null ? new HashMap<>(stepCompletedAt) : new HashMap<>();
        this.version = version;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
    }

    // ====== Getters ======

    public String getExecutionId() {
        return executionId;
    }

    public String getWorkflowId() {
        return workflowId;
    }

    public long getVersion() {
        return version;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    // ====== State Operations (Mutable) ======

    /**
     * Get the entire shared workflow state.
     * Returns a copy to maintain encapsulation.
     */
    public Map<String, Object> getState() {
        return new HashMap<>(state);
    }

    /**
     * Get a single state value by key.
     * 
     * @param key the state key
     * @return the value, or null if not set
     */
    public Object getStateValue(String key) {
        return state.get(key);
    }

    /**
     * Set a state value. This allows steps to share computed values with later steps.
     * 
     * Example: Step A computes user.creditScore, stores in state.
     *          Step B reads user.creditScore from state to decide routing.
     * 
     * @param key the state key
     * @param value the value (can be null)
     */
    public void setStateValue(String key, Object value) {
        state.put(key, value);
        this.updatedAt = Instant.now();
    }

    /**
     * Update multiple state values at once.
     */
    public void setState(Map<String, Object> newState) {
        if (newState != null) {
            state.putAll(newState);
            this.updatedAt = Instant.now();
        }
    }

    /**
     * Clear all state.
     */
    public void clearState() {
        state.clear();
        this.updatedAt = Instant.now();
    }

    // ====== Step Results Operations (Logically Immutable) ======

    /**
     * Get all step results.
     * Returns a defensive copy (immutable to caller, but internal map is mutable).
     * 
     * Step results are indexed by stepId and contain the output of each completed step.
     */
    public Map<String, Object> getStepResults() {
        return Collections.unmodifiableMap(new HashMap<>(stepResults));
    }

    /**
     * Get the output of a specific step.
     * 
     * @param stepId the step ID
     * @return the step output (Map<String, Object>), or empty map if not found
     */
    public Map<String, Object> getStepOutput(String stepId) {
        Object output = stepResults.get(stepId);
        if (output instanceof Map) {
            return Collections.unmodifiableMap((Map<String, Object>) output);
        }
        return Collections.emptyMap();
    }

    /**
     * Record the output of a completed step.
     * 
     * Called by the engine after a step completes successfully.
     * The output should be a Map<String, Object> of key-value pairs the step produced.
     * 
     * @param stepId the step ID
     * @param output the step output (Map<String, Object>)
     */
    public void recordStepOutput(String stepId, Map<String, Object> output) {
        if (output != null && !output.isEmpty()) {
            stepResults.put(stepId, output);
        }
        recordStepCompletion(stepId);
    }

    /**
     * Record when a step completed (for audit/debug purposes).
     */
    public void recordStepCompletion(String stepId) {
        stepCompletedAt.put(stepId, Instant.now());
        this.updatedAt = Instant.now();
    }

    /**
     * Get when a step completed.
     */
    public Instant getStepCompletedAt(String stepId) {
        return stepCompletedAt.get(stepId);
    }

    /**
     * Get all step completion timestamps.
     */
    public Map<String, Instant> getStepCompletedAtMap() {
        return Collections.unmodifiableMap(new HashMap<>(stepCompletedAt));
    }

    // ====== Version Management (Optimistic Locking) ======

    /**
     * Increment the version. Called by persistence layer after a successful save.
     */
    public void incrementVersion() {
        this.version++;
        this.updatedAt = Instant.now();
    }

    // ====== Size Management ======

    /**
     * Calculate the approximate size of the context in bytes.
     * 
     * Used to enforce MAX_CONTEXT_SIZE_BYTES limit.
     * Calculation: serialized JSON size of state + stepResults + stepCompletedAt.
     * 
     * @return estimated size in bytes (conservative estimate)
     */
    public long estimateSize() {
        // Rough estimate: JSON string serialization size
        long stateSize = estimateMapSize(state);
        long stepResultsSize = estimateMapSize(stepResults);
        long timestampsSize = stepCompletedAt.size() * 50; // ~50 bytes per timestamp entry
        
        return stateSize + stepResultsSize + timestampsSize;
    }

    private long estimateMapSize(Map<String, ?> map) {
        long size = 0;
        for (Map.Entry<String, ?> entry : map.entrySet()) {
            size += entry.getKey().length() * 2; // String is 2 bytes per char (UTF-16)
            Object value = entry.getValue();
            if (value instanceof String) {
                size += ((String) value).length() * 2;
            } else if (value instanceof Number) {
                size += 16; // long/double
            } else if (value instanceof Boolean) {
                size += 1;
            } else if (value instanceof Map) {
                size += estimateMapSize((Map<String, ?>) value);
            } else {
                size += 64; // Conservative estimate for complex objects
            }
        }
        return size;
    }

    /**
     * Check if context exceeds size limit.
     * 
     * @throws ContextSizeExceededException if context size > MAX_CONTEXT_SIZE_BYTES
     */
    public void validateSize() throws ContextSizeExceededException {
        long size = estimateSize();
        if (size > MAX_CONTEXT_SIZE_BYTES) {
            throw new ContextSizeExceededException(
                String.format("Execution context size (%,d bytes) exceeds limit (%,d bytes). " +
                    "Consider removing old step outputs or simplifying state structure.",
                    size, MAX_CONTEXT_SIZE_BYTES));
        }
    }

    public long getMaxContextSizeBytes() {
        return MAX_CONTEXT_SIZE_BYTES;
    }

    // ====== Utility ======

    @Override
    public String toString() {
        return "ExecutionContext{" +
                "executionId='" + executionId + '\'' +
                ", workflowId='" + workflowId + '\'' +
                ", version=" + version +
                ", stateSize=" + state.size() +
                ", stepResultsSize=" + stepResults.size() +
                ", updatedAt=" + updatedAt +
                '}';
    }

    /**
     * Creates a copy of this context (for audit or debugging).
     */
    public ExecutionContext copy() {
        return new ExecutionContext(
            this.executionId,
            this.workflowId,
            new HashMap<>(state),
            new HashMap<>(stepResults),
            new HashMap<>(stepCompletedAt),
            this.version,
            this.createdAt,
            this.updatedAt
        );
    }
}
