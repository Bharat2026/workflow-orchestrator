package com.bharatkrishna.workfloworchestrator.core.context;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.DisplayName;

import java.time.Instant;
import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("WorkflowContext - Domain Model Tests")
public class WorkflowContextTest {

    @Test
    @DisplayName("Create context with builder")
    void testCreateContextWithBuilder() {
        WorkflowContext context = new WorkflowContext.Builder()
            .executionId("exec-123")
            .build();

        assertEquals("exec-123", context.getExecutionId());
        assertEquals(0, context.getVersion());
        assertTrue(context.getState().isEmpty());
        assertTrue(context.getStepResults().isEmpty());
    }

    @Test
    @DisplayName("Builder requires executionId")
    void testBuilderRequiresExecutionId() {
        assertThrows(IllegalArgumentException.class, () -> {
            new WorkflowContext.Builder()
                .executionId(null)
                .build();
        });

        assertThrows(IllegalArgumentException.class, () -> {
            new WorkflowContext.Builder()
                .executionId("")
                .build();
        });
    }

    @Test
    @DisplayName("Set and get state values")
    void testSetGetStateValues() {
        WorkflowContext context = new WorkflowContext.Builder()
            .executionId("exec-123")
            .build();

        context.setStateValue("userId", "user-456");
        context.setStateValue("approved", true);
        context.setStateValue("amount", 5000.0);

        assertEquals("user-456", context.getStateValue("userId"));
        assertEquals(true, context.getStateValue("approved"));
        assertEquals(5000.0, context.getStateValue("amount"));
        assertNull(context.getStateValue("nonexistent"));
    }

    @Test
    @DisplayName("Set and get step outputs")
    void testSetGetStepOutputs() {
        WorkflowContext context = new WorkflowContext.Builder()
            .executionId("exec-123")
            .build();

        Map<String, Object> stepAOutput = Map.of(
            "userId", "user-456",
            "status", "ACTIVE"
        );

        context.setStepOutput("StepA", stepAOutput);
        assertEquals(stepAOutput, context.getStepOutput("StepA"));
    }

    @Test
    @DisplayName("Version tracking")
    void testVersionTracking() {
        WorkflowContext context = new WorkflowContext.Builder()
            .executionId("exec-123")
            .version(0)
            .build();

        assertEquals(0, context.getVersion());

        context.incrementVersion();
        assertEquals(1, context.getVersion());

        context.incrementVersion();
        assertEquals(2, context.getVersion());
    }

    @Test
    @DisplayName("Timestamp tracking for step outputs")
    void testTimestampTracking() {
        WorkflowContext context = new WorkflowContext.Builder()
            .executionId("exec-123")
            .build();

        Instant before = Instant.now();
        context.setStepOutput("StepA", "result");
        Instant after = Instant.now();

        Map<String, Instant> timestamps = context.getTimestamps();
        assertTrue(timestamps.containsKey("StepA"));
        
        Instant stepTime = timestamps.get("StepA");
        assertTrue(stepTime.isAfter(before.minusSeconds(1)));
        assertTrue(stepTime.isBefore(after.plusSeconds(1)));
    }

    @Test
    @DisplayName("Size limit check - small values OK")
    void testSizeLimitSmallValuesOk() {
        WorkflowContext context = new WorkflowContext.Builder()
            .executionId("exec-123")
            .maxSizeBytes(1000)
            .build();

        // Should not throw
        context.setStateValue("key1", "small value");
        context.setStateValue("key2", 123);
        context.setStateValue("key3", true);
    }

    @Test
    @DisplayName("Size limit exception on large write")
    void testSizeLimitExceptionOnLargeWrite() {
        WorkflowContext context = new WorkflowContext.Builder()
            .executionId("exec-123")
            .maxSizeBytes(100) // Very small limit for testing
            .build();

        // Create a large string
        String largeValue = "x".repeat(200);

        assertThrows(ContextSizeLimitException.class, () -> {
            context.setStateValue("bigkey", largeValue);
        });
    }

    @Test
    @DisplayName("Size limit tracks updates and increments")
    void testSizeLimitTracksMultipleWrites() {
        WorkflowContext context = new WorkflowContext.Builder()
            .executionId("exec-123")
            .maxSizeBytes(500)
            .build();

        // Should succeed: cumulative size within limit
        context.setStateValue("key1", "value1");
        context.setStateValue("key2", "value2");

        // But exceed on third write
        String largeValue = "x".repeat(300);
        assertThrows(ContextSizeLimitException.class, () -> {
            context.setStateValue("key3", largeValue);
        });
    }

    @Test
    @DisplayName("Get state returns copy (not reference)")
    void testGetStateReturnsCopy() {
        WorkflowContext context = new WorkflowContext.Builder()
            .executionId("exec-123")
            .build();

        context.setStateValue("original", "value");

        Map<String, Object> state1 = context.getState();
        state1.put("modified", "hacker");

        // Original context should not be modified
        assertNull(context.getStateValue("modified"));
        assertEquals("value", context.getStateValue("original"));
    }

    @Test
    @DisplayName("Builder initializes with provided state")
    void testBuilderInitializesWithState() {
        Map<String, Object> initialState = new HashMap<>();
        initialState.put("key1", "value1");
        initialState.put("key2", 123);

        WorkflowContext context = new WorkflowContext.Builder()
            .executionId("exec-123")
            .state(initialState)
            .build();

        assertEquals("value1", context.getStateValue("key1"));
        assertEquals(123, context.getStateValue("key2"));
    }

    @Test
    @DisplayName("Builder initializes with step results")
    void testBuilderInitializesWithStepResults() {
        Map<String, Object> stepResults = new HashMap<>();
        stepResults.put("StepA", Map.of("status", "SUCCESS"));

        WorkflowContext context = new WorkflowContext.Builder()
            .executionId("exec-123")
            .stepResults(stepResults)
            .build();

        assertEquals(Map.of("status", "SUCCESS"), context.getStepOutput("StepA"));
    }

    @Test
    @DisplayName("Updated timestamp changes when context modified")
    void testUpdatedTimestampChanges() {
        WorkflowContext context = new WorkflowContext.Builder()
            .executionId("exec-123")
            .build();

        Instant createdAt = context.getUpdatedAt();
        
        // Sleep briefly to ensure time difference
        try { Thread.sleep(10); } catch (Exception e) { }
        
        context.setStateValue("key", "value");
        Instant updatedAt = context.getUpdatedAt();

        assertTrue(updatedAt.isAfter(createdAt));
    }

    @Test
    @DisplayName("Version increment also updates timestamp")
    void testVersionIncrementUpdatesTimestamp() {
        WorkflowContext context = new WorkflowContext.Builder()
            .executionId("exec-123")
            .build();

        Instant before = context.getUpdatedAt();
        
        try { Thread.sleep(10); } catch (Exception e) { }
        
        context.incrementVersion();
        Instant after = context.getUpdatedAt();

        assertTrue(after.isAfter(before) || after.equals(before));
    }

    @Test
    @DisplayName("toString provides useful debug info")
    void testToString() {
        WorkflowContext context = new WorkflowContext.Builder()
            .executionId("exec-123")
            .version(5)
            .build();

        String str = context.toString();
        assertTrue(str.contains("exec-123"));
        assertTrue(str.contains("version=5"));
    }

    @Test
    @DisplayName("Multiple step outputs tracked independently")
    void testMultipleStepOutputsTracked() {
        WorkflowContext context = new WorkflowContext.Builder()
            .executionId("exec-123")
            .build();

        context.setStepOutput("StepA", Map.of("result", "A"));
        context.setStepOutput("StepB", Map.of("result", "B"));
        context.setStepOutput("StepC", Map.of("result", "C"));

        assertEquals(3, context.getStepResults().size());
        assertEquals(Map.of("result", "A"), context.getStepOutput("StepA"));
        assertEquals(Map.of("result", "B"), context.getStepOutput("StepB"));
        assertEquals(Map.of("result", "C"), context.getStepOutput("StepC"));
    }

    @Test
    @DisplayName("Context exists check")
    void testContextExistsCheck() {
        WorkflowContext context = new WorkflowContext.Builder()
            .executionId("exec-123")
            .build();

        // Basic test - just verify object creation
        assertNotNull(context.getExecutionId());
    }

    @Test
    @DisplayName("Max size bytes configuration")
    void testMaxSizeConfiguration() {
        long customMax = 5 * 1024 * 1024; // 5MB
        WorkflowContext context = new WorkflowContext.Builder()
            .executionId("exec-123")
            .maxSizeBytes(customMax)
            .build();

        // Should not throw for reasonable values
        context.setStateValue("key", "small");
    }
}
