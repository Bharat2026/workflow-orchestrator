package com.bharatkrishna.workfloworchestrator.runtime.repository;

import com.bharatkrishna.workfloworchestrator.runtime.model.DeadLetterEntry;
import com.bharatkrishna.workfloworchestrator.runtime.model.ExecutionAuditLog;
import com.bharatkrishna.workfloworchestrator.runtime.model.StepExecution;
import com.bharatkrishna.workfloworchestrator.runtime.model.WorkflowExecution;

import java.util.List;
import java.util.Optional;

/**
 * Interface for persisting and retrieving workflow execution state.
 * Adheres to Rule 1.1: Core domain interface, implementation will be in infrastructure.
 */
public interface ExecutionRepository {

    /**
     * Save or update a workflow execution.
     */
    void saveWorkflowExecution(WorkflowExecution execution);

    /**
     * Find a workflow execution by ID.
     */
    Optional<WorkflowExecution> findWorkflowExecution(String executionId);

    /**
     * Find a workflow execution by Idempotency Key.
     */
    Optional<WorkflowExecution> findByIdempotencyKey(String idempotencyKey);

    /**
     * Save or update a step execution.
     */
    void saveStepExecution(StepExecution stepExecution);

    /**
     * Get all step executions for a given workflow execution.
     */
    List<StepExecution> findStepExecutions(String executionId);

    /**
     * Find all workflow executions that are currently in a RUNNING state.
     * Used for recovery on startup.
     */
    List<WorkflowExecution> findRunningExecutions();

    /**
     * Polls for the next available workflow execution and locks it for the given worker.
     * This ensures that no other worker picks up the same execution.
     * @param workerId The ID of the worker claiming the execution.
     * @param lockDuration The duration for which the lock is valid.
     * @return An Optional containing the locked execution if one was found.
     */
    Optional<WorkflowExecution> pollAndLockNextExecution(String workerId, java.time.Duration lockDuration);

    /**
     * Get a summary of all workflow executions for history/audit.
     */
    List<WorkflowExecution> findAllExecutions();

    /**
     * Save a failed step to the Dead Letter Queue for manual inspection.
     */
    void saveDeadLetter(StepExecution step, Throwable error);

    /**
     * Get all dead letter entries.
     */
    List<DeadLetterEntry> findAllDeadLetters();

    /**
     * Find a specific dead letter entry by ID.
     */
    Optional<DeadLetterEntry> findDeadLetter(String id);

    /**
     * Remove a dead letter entry (e.g., after successful replay or dismissal).
     */
    void deleteDeadLetter(String id);

    /**
     * Execute a block of code within a single transaction.
     * Useful for ensuring atomicity across multiple repository calls.
     */
    void executeInTransaction(Runnable action);

    /**
     * Extends the lock for a running execution.
     * @param executionId The execution ID.
     * @param workerId The worker ID holding the lock.
     * @param duration The duration to extend the lock by.
     * @return true if the lock was successfully extended, false otherwise (e.g. lock lost or execution completed).
     */
    boolean extendLock(String executionId, String workerId, java.time.Duration duration);

    /**
     * Save an audit log entry for a workflow or step execution.
     */
    void saveAuditLog(ExecutionAuditLog auditLog);
}
