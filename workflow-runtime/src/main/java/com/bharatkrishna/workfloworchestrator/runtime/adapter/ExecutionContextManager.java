package com.bharatkrishna.workfloworchestrator.runtime.adapter;

import com.bharatkrishna.workfloworchestrator.runtime.model.ExecutionContext;
import com.bharatkrishna.workfloworchestrator.runtime.repository.ExecutionContextRepository;
import com.bharatkrishna.workfloworchestrator.runtime.repository.OptimisticLockException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Map;
import java.util.Optional;

/**
 * Manages the lifecycle and persistence of workflow execution contexts.
 * 
 * Handles:
 * - Context initialization on workflow start
 * - Context loading before step execution
 * - Context saving after step completion (with retry logic)
 * - OptimisticLockException retry with exponential backoff
 * - Null handling for backward compatibility
 * 
 * **Thread Safety**: This manager is stateless and can be used concurrently.
 * Actual thread safety is provided by the underlying repository.
 */
public class ExecutionContextManager {

    private static final Logger logger = LoggerFactory.getLogger(ExecutionContextManager.class);

    private static final int MAX_RETRIES = 3;
    private static final long BASE_RETRY_DELAY_MS = 100;

    private final ExecutionContextRepository contextRepository;

    /**
     * Create a new context manager.
     * 
     * @param contextRepository the repository for persistence (may be null for backward compat)
     */
    public ExecutionContextManager(ExecutionContextRepository contextRepository) {
        this.contextRepository = contextRepository;
    }

    /**
     * Initialize a new execution context for a workflow.
     * 
     * Called when a workflow starts. Creates a fresh context with no state/outputs.
     * 
     * @param executionId the workflow execution ID
     * @param workflowId the workflow ID
     * @return the created context, or null if repository is unavailable
     */
    public ExecutionContext initializeContext(String executionId, String workflowId) {
        if (contextRepository == null) {
            logger.debug("Context repository not available. Skipping context initialization (backward compat).");
            return null;
        }

        try {
            logger.debug("Initializing new execution context for execution '{}' workflow '{}'", executionId, workflowId);
            ExecutionContext context = contextRepository.createContext(executionId, workflowId);
            logger.debug("Successfully initialized context (version: {})", context.getVersion());
            return context;
        } catch (Exception e) {
            logger.warn("Failed to initialize execution context for '{}'. Continuing without context.", executionId, e);
            return null;
        }
    }

    /**
     * Load an existing execution context (or create if not exists).
     * 
     * Called before step execution to get the current context state.
     * 
     * @param executionId the workflow execution ID
     * @param workflowId the workflow ID (used if creating new context)
     * @return the context, or null if repository unavailable
     */
    public ExecutionContext loadOrCreateContext(String executionId, String workflowId) {
        if (contextRepository == null) {
            return null;
        }

        try {
            Optional<ExecutionContext> existing = contextRepository.loadContext(executionId);
            if (existing.isPresent()) {
                logger.debug("Loaded execution context for '{}' (version: {})", executionId, existing.get().getVersion());
                return existing.get();
            }

            logger.debug("Context not found for '{}'. Creating new context.", executionId);
            return contextRepository.createContext(executionId, workflowId);
        } catch (Exception e) {
            logger.warn("Failed to load or create context for '{}'. Continuing without context.", executionId, e);
            return null;
        }
    }

    /**
     * Save an execution context with retry logic for OptimisticLockException.
     * 
     * Implements exponential backoff retry on version conflicts (concurrent updates).
     * Max retries = 3, base delay = 100ms (so max ~800ms total wait).
     * 
     * **Important**: This should be called AFTER the step has modified the context.
     * The step executor is responsible for modifying context, this just persists.
     * 
     * @param context the context to save
     * @return true if saved successfully, false if max retries exceeded
     * @throws OptimisticLockException if max retries exceeded on version conflict
     */
    public boolean saveContextWithRetry(ExecutionContext context) {
        if (contextRepository == null || context == null) {
            return true; // No-op if repository unavailable, consider it "saved"
        }

        for (int attempt = 0; attempt < MAX_RETRIES; attempt++) {
            try {
                logger.debug("Saving execution context (attempt {}/{}). ExecutionId: '{}', Version: {}",
                        attempt + 1, MAX_RETRIES, context.getExecutionId(), context.getVersion());

                contextRepository.saveContext(context);

                logger.debug("Successfully saved context for '{}' (version now: {})",
                        context.getExecutionId(), context.getVersion());
                return true;

            } catch (OptimisticLockException e) {
                logger.warn("Optimistic lock conflict on attempt {} for context '{}' (version {}). " +
                        "Another thread may be updating context concurrently.",
                        attempt + 1, context.getExecutionId(), context.getVersion());

                if (attempt < MAX_RETRIES - 1) {
                    // Calculate exponential backoff: 100ms, 200ms, 400ms
                    long delayMs = BASE_RETRY_DELAY_MS * (long) Math.pow(2, attempt);
                    logger.debug("Retrying after {}ms...", delayMs);

                    try {
                        Thread.sleep(delayMs);
                    } catch (InterruptedException ie) {
                        Thread.currentThread().interrupt();
                        logger.error("Interrupted while waiting for retry", ie);
                        throw new RuntimeException("Interrupted while saving context", ie);
                    }

                    // Reload context to get latest version before retry
                    Optional<ExecutionContext> latest = contextRepository.loadContext(context.getExecutionId());
                    if (latest.isPresent()) {
                        // Merge any local changes back into the fresh version
                        ExecutionContext freshContext = latest.get();
                        // TODO: Implement smart merge if we want to preserve partial updates
                        // For now, just use the fresh version (simple conflict resolution)
                        context = freshContext;
                        logger.debug("Reloaded context from storage (new version: {})", context.getVersion());
                    }
                } else {
                    logger.error("Max retries ({}) exceeded for context '{}'. Giving up.",
                            MAX_RETRIES, context.getExecutionId());
                    throw e;
                }
            } catch (Exception e) {
                logger.error("Unexpected error while saving context for '{}'", context.getExecutionId(), e);
                throw e;
            }
        }

        return false; // Should not reach here
    }

    /**
     * Record a step output in the context.
     * 
     * This is typically called after a step completes successfully.
     * 
     * @param context the execution context
     * @param stepId the step ID
     * @param output the output map (may be null or empty)
     * @return the updated context
     */
    public ExecutionContext recordStepOutput(ExecutionContext context, String stepId, Map<String, Object> output) {
        if (context == null) {
            return null;
        }

        try {
            context.recordStepOutput(stepId, output != null ? output : Map.of());
            logger.debug("Recorded output for step '{}' in context '{}'", stepId, context.getExecutionId());
            return context;
        } catch (Exception e) {
            logger.warn("Failed to record output for step '{}'. Continuing.", stepId, e);
            return context;
        }
    }

    /**
     * Create an adapter for a step to interact with context.
     * 
     * This is the primary API for steps to read/write context values.
     * 
     * @param context the execution context (may be null)
     * @param stepId the step being executed
     * @return an adapter (never null, but may be in "no-op" mode if context is null)
     */
    public WorkflowContextAdapter createAdapter(ExecutionContext context, String stepId) {
        return new WorkflowContextAdapter(context, stepId);
    }

    /**
     * Check if context repository is available.
     * 
     * @return true if repository is configured, false if in backward compat mode
     */
    public boolean isAvailable() {
        return contextRepository != null;
    }
}
