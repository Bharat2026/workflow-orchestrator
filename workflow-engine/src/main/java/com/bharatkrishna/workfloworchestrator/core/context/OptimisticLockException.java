package com.bharatkrishna.workfloworchestrator.core.context;

/**
 * Thrown when optimistic locking fails (version mismatch)
 * This indicates that the context was updated by another thread/process
 * since we last read it.
 */
public class OptimisticLockException extends RuntimeException {
    private final String executionId;
    private final long expectedVersion;
    private final long actualVersion;

    public OptimisticLockException(String executionId, long expectedVersion, long actualVersion) {
        super(String.format(
            "Optimistic lock failed for execution %s. Expected version %d but found %d",
            executionId, expectedVersion, actualVersion
        ));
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
