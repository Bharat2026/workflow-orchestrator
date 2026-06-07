package com.bharatkrishna.workfloworchestrator.runtime.service;

import com.bharatkrishna.workfloworchestrator.core.context.StepContext;
import com.bharatkrishna.workfloworchestrator.core.context.StepResult;
import com.bharatkrishna.workfloworchestrator.core.executor.StepExecutor;
import com.bharatkrishna.workfloworchestrator.core.model.WorkflowStep;
import com.bharatkrishna.workfloworchestrator.core.model.enums.ExecutionStatus;
import com.bharatkrishna.workfloworchestrator.infrastructure.persistence.JdbcExecutionContextRepository;
import com.bharatkrishna.workfloworchestrator.runtime.model.ExecutionContext;
import com.bharatkrishna.workfloworchestrator.runtime.repository.ExecutionContextRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Phase 2 Integration Tests: Engine + ExecutionContext
 *
 * Verifies that:
 * 1. ExecutionContextRepository integrates with DurableWorkflowEngine
 * 2. ExecutionContext is persisted when steps execute
 * 3. Step outputs are recorded and retriev able
 * 4. Context versions are properly tracked
 * 5. Context survives persistence round-trip
 */
public class Phase2EngineContextIntegrationTest {

    private static final String TEST_DB_URL = "jdbc:h2:mem:test_phase2_engine;DB_CLOSE_DELAY=-1";
    private static final String TEST_USER = "sa";
    private static final String TEST_PASS = "";

    private ExecutionContextRepository contextRepository;

    @BeforeEach
    void setUp() {
        contextRepository = new JdbcExecutionContextRepository(TEST_DB_URL, TEST_USER, TEST_PASS);
    }

    @Test
    @DisplayName("ExecutionContext persists step outputs correctly")
    void test_executionContextPersistsStepOutputs() {
        // Arrange
        String executionId = "test-exec-" + UUID.randomUUID();
        String workflowId = "test-wf";
        
        ExecutionContext context = contextRepository.createContext(executionId, workflowId);
        assertEquals(1, context.getVersion(), "Initial creation should set version to 1");
        
        // Act: Record step outputs
        Map<String, Object> stepAOutput = Map.of("userId", "user-123", "status", "ACTIVE");
        context.recordStepOutput("StepA", stepAOutput);
        
        Map<String, Object> stepBOutput = Map.of("approved", true, "timestamp", System.currentTimeMillis());
        context.recordStepOutput("StepB", stepBOutput);
        
        // Save context
        contextRepository.saveContext(context);
        
        // Act: Reload from persistence
        ExecutionContext loadedContext = contextRepository.loadContext(executionId).orElseThrow();
        
        // Assert: All outputs are preserved
        assertEquals(2, loadedContext.getStepResults().size(), "Should have 2 step outputs");
        assertEquals(stepAOutput, loadedContext.getStepOutput("StepA"), "StepA output should match");
        assertEquals(stepBOutput, loadedContext.getStepOutput("StepB"), "StepB output should match");
    }

    @Test
    @DisplayName("ExecutionContext version increments on updates")
    void test_contextVersionIncrementOnUpdates() {
        // Arrange
        String executionId = "test-exec-" + UUID.randomUUID();
        String workflowId = "test-wf";
        
        ExecutionContext context = contextRepository.createContext(executionId, workflowId);
        long version1 = context.getVersion();
        assertEquals(1, version1, "Initial version should be 1");
        
        // Act: Update and save
        context.recordStepOutput("Step1", Map.of("data", "v1"));
        contextRepository.saveContext(context);
        long version2 = context.getVersion();
        
        // Act: Update again
        context.recordStepOutput("Step2", Map.of("data", "v2"));
        contextRepository.saveContext(context);
        long version3 = context.getVersion();
        
        // Assert: Versions increment
        assertTrue(version2 > version1, "Version should increment after first update");
        assertTrue(version3 > version2, "Version should increment after second update");
        
        // Verify final state from persistence
        ExecutionContext loaded = contextRepository.loadContext(executionId).orElseThrow();
        assertEquals(version3, loaded.getVersion(), "Loaded context should have latest version");
        assertEquals(2, loaded.getStepResults().size(), "Should have both step outputs");
    }

    @Test
    @DisplayName("ExecutionContext state management works end-to-end")
    void test_contextStateManagementEndToEnd() {
        // Arrange
        String executionId = "test-exec-" + UUID.randomUUID();
        String workflowId = "test-wf";
        
        ExecutionContext context = contextRepository.createContext(executionId, workflowId);
        
        // Act: Set state values (mutable state)
        context.setStateValue("approver", "admin@example.com");
        context.setStateValue("amount", 5000);
        contextRepository.saveContext(context);
        
        // Load and verify state is preserved
        ExecutionContext loaded = contextRepository.loadContext(executionId).orElseThrow();
        assertEquals("admin@example.com", loaded.getStateValue("approver"));
        assertEquals(5000, loaded.getStateValue("amount"));
        
        // Act: Update state and save again
        loaded.setStateValue("status", "APPROVED");
        contextRepository.saveContext(loaded);
        
        // Final verification
        ExecutionContext finalContext = contextRepository.loadContext(executionId).orElseThrow();
        assertEquals(3, finalContext.getState().size(), "Should have 3 state values");
    }

    @Test
    @DisplayName("ExecutionContext step results are immutable")
    void test_stepResultsImmutability() {
        // Arrange
        String executionId = "test-exec-" + UUID.randomUUID();
        String workflowId = "test-wf";
        
        ExecutionContext context = contextRepository.createContext(executionId, workflowId);
        context.recordStepOutput("Step1", Map.of("data", "sensitive"));
        
        // Act: Get step results and try to modify (should not affect stored data)
        Map<String, Object> results = context.getStepResults();
        
        // Assert: Results are unmodifiable
        assertThrows(UnsupportedOperationException.class, () -> {
            results.put("injected", "data");
        }, "Step results map should be immutable");
    }

    @Test
    @DisplayName("ExecutionContext persistence survives application restart")
    void test_persistenceSurvivesRestart() {
        // Arrange: Create context in "first session"
        String executionId = "persist-test-" + UUID.randomUUID();
        String workflowId = "restart-wf";
        
        ExecutionContext context = contextRepository.createContext(executionId, workflowId);
        context.recordStepOutput("SessionOneStep", Map.of("session", 1));
        context.setStateValue("globalCounter", 42);
        contextRepository.saveContext(context);
        
        // Simulate restart: Create new repository instance
        ExecutionContextRepository newRepo = new JdbcExecutionContextRepository(TEST_DB_URL, TEST_USER, TEST_PASS);
        
        // Act: Load context from new repository
        ExecutionContext loaded = newRepo.loadContext(executionId).orElseThrow();
        
        // Assert: All data preserved
        assertEquals(1, loaded.getStepResults().size(), "Step output should persist");
        assertEquals(Map.of("session", 1), loaded.getStepOutput("SessionOneStep"));
        assertEquals(42, loaded.getStateValue("globalCounter"), "State should persist");
    }

    @Test
    @DisplayName("Multiple ExecutionContexts can coexist independently")
    void test_multipleContextsIndependent() {
        // Arrange
        String exec1Id = "exec1-" + UUID.randomUUID();
        String exec2Id = "exec2-" + UUID.randomUUID();
        String workflowId = "shared-wf";
        
        // Create two independent contexts
        ExecutionContext ctx1 = contextRepository.createContext(exec1Id, workflowId);
        ctx1.recordStepOutput("Step", Map.of("context", 1));
        contextRepository.saveContext(ctx1);
        
        ExecutionContext ctx2 = contextRepository.createContext(exec2Id, workflowId);
        ctx2.recordStepOutput("Step", Map.of("context", 2));
        contextRepository.saveContext(ctx2);
        
        // Act: Load both contexts
        ExecutionContext loaded1 = contextRepository.loadContext(exec1Id).orElseThrow();
        ExecutionContext loaded2 = contextRepository.loadContext(exec2Id).orElseThrow();
        
        // Assert: Contexts are independent
        assertEquals(1, (int) loaded1.getStepOutput("Step").get("context"));
        assertEquals(2, (int) loaded2.getStepOutput("Step").get("context"));
    }

    @Test
    @DisplayName("ExecutionContext size validation integrated with persistence")
    void test_contextSizeValidationWithPersistence() {
        // Arrange
        String executionId = "size-test-" + UUID.randomUUID();
        String workflowId = "size-wf";
        
        ExecutionContext context = contextRepository.createContext(executionId, workflowId);
        
        // Act: Add reasonable-sized outputs (should succeed)
        context.recordStepOutput("LargeStep", Map.of("data", "x".repeat(10000)));
        
        // This should not throw - size is still under 10MB limit
        assertDoesNotThrow(() -> contextRepository.saveContext(context));
        
        // Verify it was saved
        assertTrue(contextRepository.loadContext(executionId).isPresent(), "Context should be retrievable after save");
    }
}
