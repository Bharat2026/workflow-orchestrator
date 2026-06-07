package com.bharatkrishna.workfloworchestrator.runtime.repository;

import com.bharatkrishna.workfloworchestrator.runtime.model.ExecutionContext;

import java.util.Optional;

/**
 * Interface for persisting and retrieving ExecutionContext.
 * 
 * The ExecutionContext holds workflow-level state and step outputs,
 * enabling data flow across steps in complex DAG workflows.
 * 
 * **Persistence guarantee**: Context must be persisted **after every step completion**
 * to enable recovery in case of failure. This ensures that step outputs are durable
 * and available to subsequent steps or after crash recovery.
 * 
 * **Concurrency control**: Uses optimistic locking (version field) to prevent lost updates
 * when multiple threads/workers access the same context.
 * 
 * Adheres to architecture rule: Interface in core, implementation in infrastructure.
 */
public interface ExecutionContextRepository {

    /**
     * Save or update an execution context.
     * 
     * **Atomicity**: Update must be atomic with respect to the context version.
     * If the context version doesn't match the database version, throw OptimisticLockException
     * (indicating lost update, likely from concurrent modification).
     * 
     * **Safety**: Always validate context size before persisting.
     * 
     * @param context the execution context to save
     * @throws OptimisticLockException if version mismatch detected
     * @throws ContextSizeExceededException if context exceeds 10MB limit
     */
    void saveContext(ExecutionContext context);

    /**
     * Load an execution context by execution ID.
     * 
     * **Lazy Loading**: Should load the context from the database (not cache).
     * This ensures fresh data, especially important after recovery or concurrent updates.
     * 
     * @param executionId the workflow execution ID
     * @return Optional containing the context, or empty if not found
     */
    Optional<ExecutionContext> loadContext(String executionId);

    /**
     * Check if a context exists for this execution.
     * 
     * @param executionId the workflow execution ID
     * @return true if context exists, false otherwise
     */
    boolean contextExists(String executionId);

    /**
     * Create an empty context for a new execution.
     * 
     * This is called when a workflow starts, initializing an empty context
     * that will be populated as steps complete.
     * 
     * @param executionId the workflow execution ID
     * @param workflowId the workflow definition ID
     * @return the new, empty ExecutionContext
     */
    ExecutionContext createContext(String executionId, String workflowId);

    /**
     * Delete a context (optional, for cleanup/archival).
     * 
     * @param executionId the workflow execution ID
     * @return true if deleted, false if not found
     */
    boolean deleteContext(String executionId);

    /**
     * Get the current version of a context without loading the full context.
     * Used for optimistic locking checks.
     * 
     * @param executionId the workflow execution ID
     * @return the current version, or -1 if context not found
     */
    long getContextVersion(String executionId);

    /**
     * Execute a block of code within a transaction wrapping context operations.
     * Ensures atomicity across multiple context operations or context + execution updates.
     * 
     * @param action the action to execute within a transaction
     */
    void executeInTransaction(Runnable action);
}
