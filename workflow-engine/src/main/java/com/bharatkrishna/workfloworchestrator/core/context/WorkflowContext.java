package com.bharatkrishna.workfloworchestrator.core.context;

import java.time.Instant;
import java.util.*;

/**
 * WorkflowContext: Shared state for a workflow execution
 * 
 * Represents the "memory" of a workflow - all state that steps read/write.
 * 
 * Contains:
 * - state: Mutable shared state (key-value pairs)
 * - stepResults: Immutable step outputs (read-only after step completes)
 * - timestamps: Audit trail (when each step completed)
 * - version: Optimistic locking version
 */
public class WorkflowContext {
    private static final long DEFAULT_MAX_SIZE_BYTES = 10 * 1024 * 1024; // 10MB

    private String executionId;
    private Map<String, Object> state;
    private Map<String, Object> stepResults;
    private Map<String, Instant> timestamps;
    private long version;
    private long maxSizeBytes;
    private Instant createdAt;
    private Instant updatedAt;

    // Private constructor - use builder
    private WorkflowContext(Builder builder) {
        this.executionId = builder.executionId;
        this.state = builder.state;
        this.stepResults = builder.stepResults;
        this.timestamps = builder.timestamps;
        this.version = builder.version;
        this.maxSizeBytes = builder.maxSizeBytes;
        this.createdAt = builder.createdAt;
        this.updatedAt = builder.updatedAt;
    }

    /**
     * Get a value from the shared state
     * @param key Key name
     * @return Value or null if not found
     */
    public Object getStateValue(String key) {
        return state.get(key);
    }

    /**
     * Set a value in the shared state
     * @param key Key name
     * @param value Value to set
     * @throws ContextSizeLimitException if context would exceed max size
     */
    public void setStateValue(String key, Object value) {
        validateSizeAfterWrite(value);
        state.put(key, value);
        this.updatedAt = Instant.now();
    }

    /**
     * Get step output (immutable)
     * @param stepId Step identifier
     * @return Step output or null if not found
     */
    public Object getStepOutput(String stepId) {
        return stepResults.get(stepId);
    }

    /**
     * Set step output
     * @param stepId Step identifier
     * @param output Step execution result
     * @throws ContextSizeLimitException if context would exceed max size
     */
    public void setStepOutput(String stepId, Object output) {
        validateSizeAfterWrite(output);
        stepResults.put(stepId, output);
        timestamps.put(stepId, Instant.now());
        this.updatedAt = Instant.now();
    }

    /**
     * Validate that adding data won't exceed size limit
     */
    private void validateSizeAfterWrite(Object value) {
        long estimatedSize = estimateSize(value);
        long currentSize = estimateSize(state) + estimateSize(stepResults);
        
        if (currentSize + estimatedSize > maxSizeBytes) {
            throw new ContextSizeLimitException(
                String.format(
                    "Context size limit exceeded. Current: %d bytes, New write: %d bytes, Max: %d bytes",
                    currentSize, estimatedSize, maxSizeBytes
                ),
                maxSizeBytes
            );
        }
    }

    /**
     * Rough estimate of object size in bytes (for limit checking)
     */
    private long estimateSize(Object obj) {
        if (obj == null) return 0;
        if (obj instanceof String) return ((String) obj).length() * 2; // UTF-16
        if (obj instanceof Number) return 16;
        if (obj instanceof Boolean) return 1;
        if (obj instanceof Map) {
            Map<?, ?> map = (Map<?, ?>) obj;
            return map.entrySet().stream()
                .mapToLong(e -> estimateSize(e.getKey()) + estimateSize(e.getValue()))
                .sum() + 48; // overhead
        }
        // For complex objects, rough estimate
        return 256;
    }

    /**
     * Get context version (for optimistic locking)
     */
    public long getVersion() {
        return version;
    }

    /**
     * Increment version (called after successful save)
     */
    public void incrementVersion() {
        this.version++;
        this.updatedAt = Instant.now();
    }

    /**
     * Get execution ID this context belongs to
     */
    public String getExecutionId() {
        return executionId;
    }

    /**
     * Get all state (returns copy to prevent external modification)
     */
    public Map<String, Object> getState() {
        return new HashMap<>(state);
    }

    /**
     * Get all step results (returns copy to prevent external modification)
     */
    public Map<String, Object> getStepResults() {
        return new HashMap<>(stepResults);
    }

    /**
     * Get timestamps of all step completions
     */
    public Map<String, Instant> getTimestamps() {
        return new HashMap<>(timestamps);
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    /**
     * Builder for WorkflowContext
     */
    public static class Builder {
        private String executionId;
        private Map<String, Object> state = new HashMap<>();
        private Map<String, Object> stepResults = new HashMap<>();
        private Map<String, Instant> timestamps = new HashMap<>();
        private long version = 0;
        private long maxSizeBytes = DEFAULT_MAX_SIZE_BYTES;
        private Instant createdAt = Instant.now();
        private Instant updatedAt = Instant.now();

        public Builder executionId(String executionId) {
            this.executionId = executionId;
            return this;
        }

        public Builder state(Map<String, Object> state) {
            this.state = state != null ? new HashMap<>(state) : new HashMap<>();
            return this;
        }

        public Builder stepResults(Map<String, Object> stepResults) {
            this.stepResults = stepResults != null ? new HashMap<>(stepResults) : new HashMap<>();
            return this;
        }

        public Builder timestamps(Map<String, Instant> timestamps) {
            this.timestamps = timestamps != null ? new HashMap<>(timestamps) : new HashMap<>();
            return this;
        }

        public Builder version(long version) {
            this.version = version;
            return this;
        }

        public Builder maxSizeBytes(long maxSizeBytes) {
            this.maxSizeBytes = maxSizeBytes;
            return this;
        }

        public Builder createdAt(Instant createdAt) {
            this.createdAt = createdAt;
            return this;
        }

        public Builder updatedAt(Instant updatedAt) {
            this.updatedAt = updatedAt;
            return this;
        }

        public WorkflowContext build() {
            if (executionId == null || executionId.isBlank()) {
                throw new IllegalArgumentException("ExecutionId is required");
            }
            return new WorkflowContext(this);
        }
    }

    @Override
    public String toString() {
        return "WorkflowContext{" +
                "executionId='" + executionId + '\'' +
                ", stateSize=" + state.size() +
                ", stepResultsSize=" + stepResults.size() +
                ", version=" + version +
                ", updatedAt=" + updatedAt +
                '}';
    }
}
