package com.bharatkrishna.workfloworchestrator.core.context;

/**
 * Repository interface for WorkflowContext persistence
 */
public interface ExecutionContextRepository {

    /**
     * Get context for an execution
     * @param executionId The execution ID
     * @return WorkflowContext or null if not found
     */
    WorkflowContext getContext(String executionId);

    /**
     * Save or update context
     * Uses optimistic locking: saves only if version matches
     * 
     * @param context The context to save
     * @throws OptimisticLockException if version mismatch (concurrent update)
     */
    void saveContext(WorkflowContext context);

    /**
     * Delete context for an execution
     * @param executionId The execution ID
     */
    void deleteContext(String executionId);

    /**
     * Check if context exists
     * @param executionId The execution ID
     * @return true if context exists, false otherwise
     */
    boolean contextExists(String executionId);
}
