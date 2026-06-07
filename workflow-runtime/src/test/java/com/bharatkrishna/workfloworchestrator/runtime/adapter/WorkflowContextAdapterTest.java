package com.bharatkrishna.workfloworchestrator.runtime.adapter;

import com.bharatkrishna.workfloworchestrator.runtime.model.ExecutionContext;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests for WorkflowContextAdapter.
 * 
 * Tests focus on:
 * - Type-safe value access (getValue with type parameter)
 * - Value persistence (setValue, getAllState)
 * - Step output retrieval (getStepOutput)
 * - Null handling and backward compatibility
 * - Defensive copying for collections
 * - Counter operations
 * - State merging
 */
@DisplayName("WorkflowContextAdapter Unit Tests")
class WorkflowContextAdapterTest {

    private ExecutionContext context;
    private WorkflowContextAdapter adapter;
    private String executionId = "test-exec-123";
    private String workflowId = "workflow-456";
    private String stepId = "step-A";

    @BeforeEach
    void setUp() {
        context = new ExecutionContext(executionId, workflowId);
        adapter = new WorkflowContextAdapter(context, stepId);
    }

    // =========== getValue() Tests ===========

    @Test
    @DisplayName("getValue should return value for existing key")
    void testGetValueExistingKey() {
        context.setStateValue("user_id", "user-123");
        
        Object result = adapter.getValue("user_id");
        
        assertEquals("user-123", result);
    }

    @Test
    @DisplayName("getValue should return null for missing key")
    void testGetValueMissingKey() {
        Object result = adapter.getValue("non_existent_key");
        
        assertNull(result);
    }

    @Test
    @DisplayName("getValue with type should return typed value")
    void testGetValueWithType() {
        context.setStateValue("count", 42);
        
        Integer result = adapter.getValue("count", Integer.class);
        
        assertEquals(42, result);
    }

    @Test
    @DisplayName("getValue with type should return null for missing key")
    void testGetValueWithTypeMissingKey() {
        Integer result = adapter.getValue("missing_count", Integer.class);
        
        assertNull(result);
    }

    @Test
    @DisplayName("getValue with type should handle type mismatch gracefully")
    void testGetValueWithTypeTypeMismatch() {
        context.setStateValue("value", "not-a-number");
        
        // Should return null when type doesn't match or throws exception
        try {
            Integer result = adapter.getValue("value", Integer.class);
            assertNull(result);
        } catch (ClassCastException e) {
            // Acceptable behavior - can't cast String to Integer
            assertTrue(true);
        }
    }

    // =========== setValue() Tests ===========

    @Test
    @DisplayName("setValue should store value in context")
    void testSetValue() {
        adapter.setValue("userId", "user-999");
        
        String result = adapter.getValue("userId", String.class);
        assertEquals("user-999", result);
    }

    @Test
    @DisplayName("setValue should overwrite existing value")
    void testSetValueOverwrite() {
        Map<String, Object> initialState = new HashMap<>();
        initialState.put("key", "old-value");
        context.setState(initialState);
        
        adapter.setValue("key", "new-value");
        
        String result = adapter.getValue("key", String.class);
        assertEquals("new-value", result);
    }

    @Test
    @DisplayName("setValue should handle null value (store as null)")
    void testSetValueNull() {
        adapter.setValue("key", null);
        
        Object result = adapter.getValue("key");
        assertNull(result);
    }

    @Test
    @DisplayName("setValue should handle complex objects")
    void testSetValueComplexObject() {
        Map<String, Object> userData = new HashMap<>();
        userData.put("name", "Alice");
        userData.put("age", 30);
        
        adapter.setValue("user_data", userData);
        
        Object result = adapter.getValue("user_data");
        assertNotNull(result);
        assertTrue(result instanceof Map);
    }

    // =========== getStepOutput() Tests ===========

    @Test
    @DisplayName("getStepOutput should return step output when exists")
    void testGetStepOutput() {
        Map<String, Object> output = new HashMap<>();
        output.put("result", "success");
        output.put("count", 5);
        context.recordStepOutput("previousStep", output);
        
        Map<String, Object> result = adapter.getStepOutput("previousStep");
        
        assertNotNull(result);
        assertEquals("success", result.get("result"));
        assertEquals(5, result.get("count"));
    }

    @Test
    @DisplayName("getStepOutput should return empty map for missing step")
    void testGetStepOutputMissingStep() {
        Map<String, Object> result = adapter.getStepOutput("non-existent-step");
        
        assertNotNull(result);
        assertTrue(result.isEmpty());
    }

    @Test
    @DisplayName("getStepOutput should provide defensive copy")
    void testGetStepOutputDefensiveCopy() {
        Map<String, Object> output = new HashMap<>();
        output.put("original_key", "original_value");
        context.recordStepOutput("step-1", output);
        
        Map<String, Object> retrieved = adapter.getStepOutput("step-1");
        retrieved.put("modified_key", "modified_value");
        
        Map<String, Object> retrieved2 = adapter.getStepOutput("step-1");
        assertFalse(retrieved2.containsKey("modified_key"), "Changes to copy should not affect original");
    }

    // =========== getAllState() Tests ===========

    @Test
    @DisplayName("getAllState should return current context state")
    void testGetAllState() {
        context.setStateValue("key1", "value1");
        context.setStateValue("key2", 123);
        
        Map<String, Object> state = adapter.getAllState();
        
        assertNotNull(state);
        assertEquals("value1", state.get("key1"));
        assertEquals(123, state.get("key2"));
    }

    @Test
    @DisplayName("getAllState should return empty map for fresh context")
    void testGetAllStateEmpty() {
        Map<String, Object> state = adapter.getAllState();
        
        assertNotNull(state);
        assertTrue(state.isEmpty());
    }

    // =========== incrementCounter() Tests ===========

    @Test
    @DisplayName("incrementCounter should increment existing counter")
    void testIncrementCounterExisting() {
        context.setStateValue("counter", 5);
        
        long result = adapter.incrementCounter("counter");
        
        assertEquals(6L, result);
        assertEquals(6L, adapter.getValue("counter", Long.class));
    }

    @Test
    @DisplayName("incrementCounter should initialize counter at 1 if missing")
    void testIncrementCounterMissing() {
        long result = adapter.incrementCounter("new_counter");
        
        assertEquals(1L, result);
    }

    @Test
    @DisplayName("incrementCounter should handle zero value")
    void testIncrementCounterZero() {
        context.setStateValue("counter", 0);
        
        long result = adapter.incrementCounter("counter");
        
        assertEquals(1L, result);
    }

    // =========== mergeState() Tests ===========

    @Test
    @DisplayName("mergeState should merge provided state into context")
    void testMergeState() {
        context.setStateValue("existing_key", "existing_value");
        
        Map<String, Object> newState = new HashMap<>();
        newState.put("new_key", "new_value");
        newState.put("existing_key", "updated_value");
        
        adapter.mergeState(newState);
        
        assertEquals("new_value", adapter.getValue("new_key"));
        assertEquals("updated_value", adapter.getValue("existing_key"));
    }

    @Test
    @DisplayName("mergeState should handle null map")
    void testMergeStateNull() {
        context.setStateValue("key", "value");
        
        adapter.mergeState(null);
        
        assertEquals("value", adapter.getValue("key"));
    }

    @Test
    @DisplayName("mergeState should handle empty map")
    void testMergeStateEmpty() {
        context.setStateValue("key", "value");
        
        adapter.mergeState(new HashMap<>());
        
        assertEquals("value", adapter.getValue("key"));
    }

    // =========== Null Context Tests (Backward Compatibility) ===========

    @Test
    @DisplayName("getValue should return null when context is null")
    void testGetValueNullContext() {
        WorkflowContextAdapter nullContextAdapter = new WorkflowContextAdapter(null, stepId);
        
        Object result = nullContextAdapter.getValue("key");
        
        assertNull(result);
    }

    @Test
    @DisplayName("setValue should be no-op when context is null")
    void testSetValueNullContext() {
        WorkflowContextAdapter nullContextAdapter = new WorkflowContextAdapter(null, stepId);
        
        assertDoesNotThrow(() -> nullContextAdapter.setValue("key", "value"));
    }

    @Test
    @DisplayName("getStepOutput should return empty map when context is null")
    void testGetStepOutputNullContext() {
        WorkflowContextAdapter nullContextAdapter = new WorkflowContextAdapter(null, stepId);
        
        Map<String, Object> result = nullContextAdapter.getStepOutput("step");
        
        assertNotNull(result);
        assertTrue(result.isEmpty());
    }

    @Test
    @DisplayName("getAllState should return empty map when context is null")
    void testGetAllStateNullContext() {
        WorkflowContextAdapter nullContextAdapter = new WorkflowContextAdapter(null, stepId);
        
        Map<String, Object> state = nullContextAdapter.getAllState();
        
        assertNotNull(state);
        assertTrue(state.isEmpty());
    }

    @Test
    @DisplayName("incrementCounter should return 1 when context is null")
    void testIncrementCounterNullContext() {
        WorkflowContextAdapter nullContextAdapter = new WorkflowContextAdapter(null, stepId);
        
        long result = nullContextAdapter.incrementCounter("counter");
        
        assertEquals(1L, result);
    }

    @Test
    @DisplayName("mergeState should be no-op when context is null")
    void testMergeStateNullContext() {
        WorkflowContextAdapter nullContextAdapter = new WorkflowContextAdapter(null, stepId);
        
        assertDoesNotThrow(() -> {
            Map<String, Object> state = new HashMap<>();
            state.put("key", "value");
            nullContextAdapter.mergeState(state);
        });
    }

    // =========== Integration Scenarios ===========

    @Test
    @DisplayName("Multiple setValue and getValue operations")
    void testMultipleOperations() {
        adapter.setValue("user_id", "user-123");
        adapter.setValue("session_id", "session-456");
        adapter.setValue("timestamp", System.currentTimeMillis());
        
        assertEquals("user-123", adapter.getValue("user_id"));
        assertEquals("session-456", adapter.getValue("session_id"));
        assertNotNull(adapter.getValue("timestamp", Long.class));
    }

    @Test
    @DisplayName("Scenario: Store previous step output and read in current step")
    void testCrossStepDataFlow() {
        // Simulate previous step storing output
        Map<String, Object> prevStepOutput = new HashMap<>();
        prevStepOutput.put("processed_count", 100);
        prevStepOutput.put("status", "success");
        context.recordStepOutput("previous-step", prevStepOutput);
        
        // Current step reads and uses that output
        Map<String, Object> input = adapter.getStepOutput("previous-step");
        assertEquals(100, input.get("processed_count"));
        
        // Current step stores its own output
        adapter.setValue("current_result", "processed");
        adapter.setValue("error_count", 0);
        
        assertEquals("processed", adapter.getValue("current_result"));
    }
}
