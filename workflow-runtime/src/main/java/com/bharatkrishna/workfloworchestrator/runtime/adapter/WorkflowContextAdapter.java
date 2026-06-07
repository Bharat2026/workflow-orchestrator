package com.bharatkrishna.workfloworchestrator.runtime.adapter;

import com.bharatkrishna.workfloworchestrator.runtime.model.ExecutionContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

/**
 * Adapter that provides a clean, type-safe API for steps to interact with workflow execution context.
 * 
 * This allows steps to:
 * - Read values from shared workflow state
 * - Write values to shared workflow state
 * - Access outputs from previously-executed steps
 * - Query the full context for inspection
 * 
 * **Example Usage in a Step**:
 * ```java
 * public class UserValidationStep implements StepHandler {
 *     public Map<String, Object> execute(WorkflowContextAdapter context) {
 *         // Read from context (e.g., user ID from FetchUserStep)
 *         String userId = context.getValue("user.id", String.class);
 *         
 *         // Access output from a previous step
 *         Map<String, Object> userData = context.getStepOutput("FetchUserStep");
 *         
 *         // Write validation result back to context
 *         boolean isValid = validateUser(userData);
 *         context.setValue("user.validated", isValid);
 *         
 *         return Map.of("status", "valid");
 *     }
 * }
 * ```
 * 
 * **Thread Safety**: Individual instances are NOT thread-safe. Each step execution
 * gets its own adapter instance, so no shared state between concurrent step threads.
 * 
 * **Null Handling**: 
 * - `getValue()` returns null if key not found (unless default provided)
 * - `getStepOutput()` returns empty map if step not found
 * - Calling `setValue()` with null removes the key
 */
public class WorkflowContextAdapter {

    private static final Logger logger = LoggerFactory.getLogger(WorkflowContextAdapter.class);

    private final ExecutionContext executionContext;
    private final String stepId;

    /**
     * Create an adapter for a specific step's context access.
     * 
     * @param executionContext the workflow-level execution context (may be null for backward compatibility)
     * @param stepId the ID of the step being executed (for debugging)
     */
    public WorkflowContextAdapter(ExecutionContext executionContext, String stepId) {
        this.executionContext = executionContext;
        this.stepId = stepId;
    }

    /**
     * Get a value from the shared workflow state.
     * 
     * @param key the state key
     * @return the value, or null if not found
     */
    public Object getValue(String key) {
        if (executionContext == null) {
            return null;
        }
        return executionContext.getStateValue(key);
    }

    /**
     * Get a value from the shared workflow state with a default.
     * 
     * @param key the state key
     * @param defaultValue the default if key not found
     * @return the value, or defaultValue if not found
     */
    public Object getValue(String key, Object defaultValue) {
        Object value = getValue(key);
        return value != null ? value : defaultValue;
    }

    /**
     * Get a value from the shared workflow state, cast to a specific type.
     * 
     * @param key the state key
     * @param type the expected type
     * @param <T> the type parameter
     * @return the value cast to type T, or null if not found or wrong type
     */
    public <T> T getValue(String key, Class<T> type) {
        Object value = getValue(key);
        if (value == null) {
            return null;
        }
        if (type.isAssignableFrom(value.getClass())) {
            return type.cast(value);
        }
        logger.warn("Context value for key '{}' is not a {}, got {}. Returning null.",
                key, type.getSimpleName(), value.getClass().getSimpleName());
        return null;
    }

    /**
     * Set a value in the shared workflow state.
     * 
     * **Important**: Changes are NOT automatically persisted. The engine is responsible
     * for calling ExecutionContextRepository.saveContext() after step completion.
     * 
     * @param key the state key
     * @param value the value (use null to remove key)
     */
    public void setValue(String key, Object value) {
        if (executionContext == null) {
            logger.debug("Execution context is null. State modifications are ignored (backward compat mode).");
            return;
        }
        executionContext.setStateValue(key, value);
    }

    /**
     * Get all values from the shared workflow state (defensive copy).
     * 
     * @return a snapshot of the current state
     */
    public Map<String, Object> getAllState() {
        if (executionContext == null) {
            return Collections.emptyMap();
        }
        return new HashMap<>(executionContext.getState());
    }

    /**
     * Get the output map from a previously-executed step.
     * 
     * **Caution**: This is only populated AFTER a step completes. During execution,
     * you cannot access outputs from steps still running (or not yet started).
     * 
     * @param stepId the ID of the source step
     * @return the step output map, or empty map if not found
     */
    public Map<String, Object> getStepOutput(String stepId) {
        if (executionContext == null) {
            return Collections.emptyMap();
        }
        Object output = executionContext.getStepOutput(stepId);
        if (output instanceof Map) {
            return new HashMap<>((Map<String, Object>) output);
        }
        if (output != null) {
            logger.warn("Step output for '{}' is not a map, got {}. Returning empty map.",
                    stepId, output.getClass().getSimpleName());
        }
        return Collections.emptyMap();
    }

    /**
     * Get a specific value from a step's output.
     * 
     * @param stepId the ID of the source step
     * @param key the output key
     * @return the value, or null if not found
     */
    public Object getStepOutputValue(String stepId, String key) {
        Map<String, Object> output = getStepOutput(stepId);
        return output.get(key);
    }

    /**
     * Increment an integer value in the shared state (or initialize to 1 if not found).
     * 
     * **Convenience method** for counters, attempts, etc.
     * 
     * @param key the state key
     * @return the new value
     */
    public long incrementCounter(String key) {
        long current = 0;
        Object value = getValue(key);
        if (value instanceof Number) {
            current = ((Number) value).longValue();
        }
        long newValue = current + 1;
        setValue(key, newValue);
        return newValue;
    }

    /**
     * Merge a map into the shared state (for bulk updates).
     * 
     * @param updates the updates to merge
     */
    public void mergeState(Map<String, Object> updates) {
        if (executionContext == null) {
            return;
        }
        if (updates != null) {
            updates.forEach(this::setValue);
        }
    }

    /**
     * Get the execution ID (for logging/debugging).
     * 
     * @return the execution ID
     */
    public String getExecutionId() {
        return executionContext != null ? executionContext.getExecutionId() : "unknown";
    }

    /**
     * Get the workflow ID (for logging/debugging).
     * 
     * @return the workflow ID
     */
    public String getWorkflowId() {
        return executionContext != null ? executionContext.getWorkflowId() : "unknown";
    }

    /**
     * Get the version of the context (for optimistic locking awareness).
     * 
     * @return the current version number
     */
    public long getVersion() {
        return executionContext != null ? executionContext.getVersion() : 0;
    }

    /**
     * Check if context is available (for backward compatibility checks).
     * 
     * @return true if context is available, false if null (v3.0 compat mode)
     */
    public boolean isContextAvailable() {
        return executionContext != null;
    }

    @Override
    public String toString() {
        return "WorkflowContextAdapter{" +
                "executionId='" + getExecutionId() + '\'' +
                ", stepId='" + stepId + '\'' +
                ", available=" + isContextAvailable() +
                ", version=" + getVersion() +
                '}';
    }
}
