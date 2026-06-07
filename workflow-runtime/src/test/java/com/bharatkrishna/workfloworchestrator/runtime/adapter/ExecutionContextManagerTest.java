package com.bharatkrishna.workfloworchestrator.runtime.adapter;

import com.bharatkrishna.workfloworchestrator.runtime.model.ExecutionContext;
import com.bharatkrishna.workfloworchestrator.runtime.repository.ExecutionContextRepository;
import com.bharatkrishna.workfloworchestrator.runtime.repository.OptimisticLockException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

/**
 * Unit tests for ExecutionContextManager.
 * 
 * Tests focus on:
 * - Context initialization for new executions
 * - Context loading or creation (idempotent)
 * - Context saving with retry logic for OptimisticLockException
 * - Step output recording
 * - Adapter creation
 * - Null handling and graceful degradation
 */
@DisplayName("ExecutionContextManager Unit Tests")
class ExecutionContextManagerTest {

    @Mock
    private ExecutionContextRepository contextRepository;

    private ExecutionContextManager manager;
    private String executionId = "exec-123";
    private String workflowId = "workflow-456";
    private String stepId = "step-A";

    @BeforeEach
    void setUp() {
        MockitoAnnotations.openMocks(this);
        manager = new ExecutionContextManager(contextRepository);
    }

    // =========== initializeContext() Tests ===========

    @Test
    @DisplayName("initializeContext should create fresh context")
    void testInitializeContext() {
        when(contextRepository.createContext(anyString(), anyString()))
                .thenAnswer(inv -> new ExecutionContext(inv.getArgument(0), inv.getArgument(1)));
        
        ExecutionContext result = manager.initializeContext(executionId, workflowId);
        
        assertNotNull(result);
        assertEquals(executionId, result.getExecutionId());
        assertEquals(workflowId, result.getWorkflowId());
        assertNotNull(result.getState());
    }

    @Test
    @DisplayName("initializeContext should persist context via repository")
    void testInitializeContextPersists() {
        when(contextRepository.createContext(anyString(), anyString()))
                .thenAnswer(inv -> new ExecutionContext(inv.getArgument(0), inv.getArgument(1)));
        
        ExecutionContext result = manager.initializeContext(executionId, workflowId);
        
        assertNotNull(result);
        verify(contextRepository).createContext(executionId, workflowId);
    }

    @Test
    @DisplayName("initializeContext should handle repository null gracefully")
    void testInitializeContextNullRepository() {
        ExecutionContextManager managerNoRepo = new ExecutionContextManager(null);
        
        // Should not throw - returns null context
        ExecutionContext result = managerNoRepo.initializeContext(executionId, workflowId);
        
        assertNull(result);
    }

    @Test
    @DisplayName("initializeContext should handle repository exception")
    void testInitializeContextRepositoryException() {
        when(contextRepository.createContext(anyString(), anyString()))
                .thenThrow(new RuntimeException("Repository error"));
        
        // Should not throw - returns null context on error
        ExecutionContext result = manager.initializeContext(executionId, workflowId);
        
        assertNull(result);
    }

    // =========== loadOrCreateContext() Tests ===========

    @Test
    @DisplayName("loadOrCreateContext should load existing context")
    void testLoadOrCreateContextExists() {
        ExecutionContext existing = new ExecutionContext(executionId, workflowId);
        existing.setStateValue("key", "value");
        when(contextRepository.loadContext(executionId))
                .thenReturn(Optional.of(existing));
        
        ExecutionContext result = manager.loadOrCreateContext(executionId, workflowId);
        
        assertNotNull(result);
        assertEquals("value", result.getState().get("key"));
    }

    @Test
    @DisplayName("loadOrCreateContext should create new context if not found")
    void testLoadOrCreateContextNotFound() {
        when(contextRepository.loadContext(executionId))
                .thenReturn(Optional.empty());
        when(contextRepository.createContext(executionId, workflowId))
                .thenAnswer(inv -> new ExecutionContext(inv.getArgument(0), inv.getArgument(1)));
        
        ExecutionContext result = manager.loadOrCreateContext(executionId, workflowId);
        
        assertNotNull(result);
        assertEquals(executionId, result.getExecutionId());
        verify(contextRepository).createContext(executionId, workflowId);
    }

    @Test
    @DisplayName("loadOrCreateContext should return null if repository is null")
    void testLoadOrCreateContextNullRepository() {
        ExecutionContextManager managerNoRepo = new ExecutionContextManager(null);
        
        ExecutionContext result = managerNoRepo.loadOrCreateContext(executionId, workflowId);
        
        assertNull(result);
    }

    @Test
    @DisplayName("loadOrCreateContext should handle load exception gracefully")
    void testLoadOrCreateContextLoadException() {
        when(contextRepository.loadContext(executionId))
                .thenThrow(new RuntimeException("Load failed"));
        
        ExecutionContext result = manager.loadOrCreateContext(executionId, workflowId);
        
        assertNull(result);
    }

    // =========== saveContextWithRetry() Tests ===========

    @Test
    @DisplayName("saveContextWithRetry should save context successfully")
    void testSaveContextWithRetrySuccess() {
        ExecutionContext context = new ExecutionContext(executionId, workflowId);
        
        manager.saveContextWithRetry(context);
        
        verify(contextRepository).saveContext(context);
    }

    @Test
    @DisplayName("saveContextWithRetry should handle OptimisticLockException with retry")
    void testSaveContextWithRetryOptimisticLock() {
        ExecutionContext context = new ExecutionContext(executionId, workflowId);
        
        ExecutionContext freshContext = new ExecutionContext(executionId, workflowId);
        
        // First call throws OptimisticLockException, second succeeds
        doThrow(new OptimisticLockException(executionId, 1L, 2L))
                .doNothing()
                .when(contextRepository).saveContext(any());
        when(contextRepository.loadContext(executionId))
                .thenReturn(Optional.of(freshContext));
        
        manager.saveContextWithRetry(context);
        
        // Should have attempted save, failed, reloaded, and retried
        verify(contextRepository, times(2)).saveContext(any());
        verify(contextRepository).loadContext(executionId);
    }

    @Test
    @DisplayName("saveContextWithRetry should give up after max retries")
    void testSaveContextWithRetryMaxRetresExceeded() {
        ExecutionContext context = new ExecutionContext(executionId, workflowId);
        
        // Always throw OptimisticLockException
        doThrow(new OptimisticLockException(executionId, 1L, 2L))
                .when(contextRepository).saveContext(any());
        when(contextRepository.loadContext(executionId))
                .thenReturn(Optional.of(new ExecutionContext(executionId, workflowId)));
        
        assertThrows(OptimisticLockException.class, () -> manager.saveContextWithRetry(context));
        
        // Should have tried multiple times (MAX_RETRIES + 1)
        verify(contextRepository, atLeast(3)).saveContext(any());
    }

    @Test
    @DisplayName("saveContextWithRetry should handle null repository")
    void testSaveContextWithRetryNullRepository() {
        ExecutionContextManager managerNoRepo = new ExecutionContextManager(null);
        ExecutionContext context = new ExecutionContext(executionId, workflowId);
        
        // Should not throw when repository is null
        managerNoRepo.saveContextWithRetry(context);
    }

    @Test
    @DisplayName("saveContextWithRetry should propagate non-OptimisticLock exceptions")
    void testSaveContextWithRetryOtherException() {
        ExecutionContext context = new ExecutionContext(executionId, workflowId);
        RuntimeException customException = new RuntimeException("Custom error");
        doThrow(customException).when(contextRepository).saveContext(any());
        
        assertThrows(RuntimeException.class, () -> manager.saveContextWithRetry(context));
    }

    // =========== recordStepOutput() Tests ===========

    @Test
    @DisplayName("recordStepOutput should store step output in context")
    void testRecordStepOutput() {
        ExecutionContext context = new ExecutionContext(executionId, workflowId);
        Map<String, Object> output = new HashMap<>();
        output.put("result", "success");
        output.put("count", 42);
        
        manager.recordStepOutput(context, stepId, output);
        
        Map<String, Object> recorded = context.getStepOutput(stepId);
        assertNotNull(recorded);
        assertEquals("success", recorded.get("result"));
        assertEquals(42, recorded.get("count"));
    }

    @Test
    @DisplayName("recordStepOutput should replace previous output")
    void testRecordStepOutputReplace() {
        ExecutionContext context = new ExecutionContext(executionId, workflowId);
        
        Map<String, Object> output1 = new HashMap<>();
        output1.put("attempt", 1);
        context.recordStepOutput(stepId, output1);
        
        Map<String, Object> output2 = new HashMap<>();
        output2.put("attempt", 2);
        
        manager.recordStepOutput(context, stepId, output2);
        
        Map<String, Object> recorded = context.getStepOutput(stepId);
        assertEquals(2, recorded.get("attempt"));
    }

    @Test
    @DisplayName("recordStepOutput should handle null output")
    void testRecordStepOutputNull() {
        ExecutionContext context = new ExecutionContext(executionId, workflowId);
        
        manager.recordStepOutput(context, stepId, null);
        
        Map<String, Object> recorded = context.getStepOutput(stepId);
        assertTrue(recorded.isEmpty());
    }

    @Test
    @DisplayName("recordStepOutput should handle null context")
    void testRecordStepOutputNullContext() {
        Map<String, Object> output = new HashMap<>();
        output.put("result", "success");
        
        // Should not throw
        assertDoesNotThrow(() -> manager.recordStepOutput(null, stepId, output));
    }

    // =========== createAdapter() Tests ===========

    @Test
    @DisplayName("createAdapter should create adapter wrapping context")
    void testCreateAdapter() {
        ExecutionContext context = new ExecutionContext(executionId, workflowId);
        
        WorkflowContextAdapter adapter = manager.createAdapter(context, stepId);
        
        assertNotNull(adapter);
        // Verify adapter can access context state
        adapter.setValue("test_key", "test_value");
        assertEquals("test_value", adapter.getValue("test_key"));
    }

    @Test
    @DisplayName("createAdapter should handle null context")
    void testCreateAdapterNullContext() {
        WorkflowContextAdapter adapter = manager.createAdapter(null, stepId);
        
        assertNotNull(adapter);
        // Adapter should handle null context gracefully
        adapter.setValue("key", "value");
        assertNull(adapter.getValue("key"));
    }

    // =========== Integration Scenarios ===========

    @Test
    @DisplayName("Scenario: Initialize context, record output, save with retry")
    void testFullLifecycle() {
        when(contextRepository.createContext(executionId, workflowId))
                .thenAnswer(inv -> new ExecutionContext(inv.getArgument(0), inv.getArgument(1)));
        
        // Initialize
        ExecutionContext context = manager.initializeContext(executionId, workflowId);
        assertNotNull(context);
        
        // Record output
        Map<String, Object> output = new HashMap<>();
        output.put("status", "complete");
        manager.recordStepOutput(context, stepId, output);
        
        // Save
        manager.saveContextWithRetry(context);
        
        verify(contextRepository).createContext(executionId, workflowId);
        verify(contextRepository).saveContext(context);
    }

    @Test
    @DisplayName("Scenario: Load existing context, use adapter, save")
    void testLoadAndUseAdapter() {
        ExecutionContext existing = new ExecutionContext(executionId, workflowId);
        existing.setStateValue("existing_key", "existing_value");
        when(contextRepository.loadContext(executionId))
                .thenReturn(Optional.of(existing));
        
        // Load
        ExecutionContext context = manager.loadOrCreateContext(executionId, workflowId);
        
        // Use adapter
        WorkflowContextAdapter adapter = manager.createAdapter(context, stepId);
        adapter.setValue("new_key", "new_value");
        
        // Verify both old and new state
        assertEquals("existing_value", adapter.getValue("existing_key"));
        assertEquals("new_value", adapter.getValue("new_key"));
        
        // Save
        manager.saveContextWithRetry(context);
        verify(contextRepository).saveContext(context);
    }

    @Test
    @DisplayName("Scenario: Multiple steps recording output in sequence")
    void testMultipleStepOutputs() {
        when(contextRepository.createContext(executionId, workflowId))
                .thenAnswer(inv -> new ExecutionContext(inv.getArgument(0), inv.getArgument(1)));
        
        ExecutionContext context = manager.initializeContext(executionId, workflowId);
        
        // Step A outputs
        Map<String, Object> outputA = new HashMap<>();
        outputA.put("processed", true);
        manager.recordStepOutput(context, "step-A", outputA);
        
        // Step B outputs
        Map<String, Object> outputB = new HashMap<>();
        outputB.put("count", 100);
        manager.recordStepOutput(context, "step-B", outputB);
        
        // Step C reads both
        WorkflowContextAdapter adapterC = manager.createAdapter(context, "step-C");
        Map<String, Object> inputA = adapterC.getStepOutput("step-A");
        Map<String, Object> inputB = adapterC.getStepOutput("step-B");
        
        assertEquals(true, inputA.get("processed"));
        assertEquals(100, inputB.get("count"));
    }
}
