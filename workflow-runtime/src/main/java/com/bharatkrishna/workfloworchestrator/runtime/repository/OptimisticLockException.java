package com.bharatkrishna.workfloworchestrator.runtime.repository;

/**
 * Thrown when an optimistic locking conflict is detected during write operations.
 * 
 * This indicates that the context version in memory doesn't match the database version,
 * likely due to concurrent modifications from another thread/worker.
 * 
 * **Recovery Strategy**: Callers should:
 * 1. Load the latest context (fresh version)
 * 2. Reapply their changes
 * 3. Retry the save
 * 
 * This is part of the V3 data consistency strategy to handle concurrent step execution
 * in parallel DAG workflows without locks.
 */
public class OptimisticLockException extends RuntimeException {
    
    private final String executionId;
    private final long expectedVersion;
    private final long actualVersion;

    public OptimisticLockException(String executionId, long expectedVersion, long actualVersion) {
        super(String.format(
            "Optimistic lock conflict for execution %s. Expected version %d but found %d. " +
            "Context was modified concurrently. Retry with fresh context.",
            executionId, expectedVersion, actualVersion));
        this.executionId = executionId;
        this.expectedVersion = expectedVersion;
        this.actualVersion = actualVersion;
    }

    public String getExecutionId() {
        return executionId;
    }

    public long getExpectedVersion() {
        return expectedVersion;
    }

    public long getActualVersion() {
        return actualVersion;
    }
}
