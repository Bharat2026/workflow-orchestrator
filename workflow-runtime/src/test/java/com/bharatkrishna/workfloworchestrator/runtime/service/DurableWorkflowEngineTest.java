package com.bharatkrishna.workfloworchestrator.runtime.service;

import com.bharatkrishna.workfloworchestrator.core.context.StepContext;
import com.bharatkrishna.workfloworchestrator.core.context.StepResult;
import com.bharatkrishna.workfloworchestrator.core.executor.StepExecutor;
import com.bharatkrishna.workfloworchestrator.core.executor.impl.SimpleStepExecutor;
import com.bharatkrishna.workfloworchestrator.core.engine.retry.impl.FixedIntervalRetryPolicy;
import com.bharatkrishna.workfloworchestrator.core.engine.transition.impl.SimpleTransitionResolver;
import com.bharatkrishna.workfloworchestrator.core.engine.validation.WorkflowValidator;
import com.bharatkrishna.workfloworchestrator.core.model.*;
import com.bharatkrishna.workfloworchestrator.core.model.enums.StepType;
import com.bharatkrishna.workfloworchestrator.core.model.enums.WorkflowStatus;
import com.bharatkrishna.workfloworchestrator.core.model.enums.ExecutionStatus;
import com.bharatkrishna.workfloworchestrator.runtime.repository.ExecutionRepository;
import com.bharatkrishna.workfloworchestrator.runtime.repository.impl.InMemoryExecutionRepository;
import com.bharatkrishna.workfloworchestrator.runtime.model.WorkflowExecution;
import com.bharatkrishna.workfloworchestrator.runtime.model.StepExecution;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

class DurableWorkflowEngineTest {

    private ExecutionRepository repository;
    private DurableWorkflowEngine engine;
    private WorkflowDefinition definition;
    private java.util.concurrent.ExecutorService synchronousExecutor;

    @BeforeEach
    void setUp() {
        repository = new InMemoryExecutionRepository();
        
        synchronousExecutor = new java.util.concurrent.AbstractExecutorService() {
            private boolean shutdown = false;
            public void shutdown() { shutdown = true; }
            public List<Runnable> shutdownNow() { shutdown = true; return Collections.emptyList(); }
            public boolean isShutdown() { return shutdown; }
            public boolean isTerminated() { return shutdown; }
            public boolean awaitTermination(long timeout, java.util.concurrent.TimeUnit unit) { return true; }
            public void execute(Runnable command) { command.run(); }
        };

        // Setup engine with fixed interval retry (2 attempts, 100ms delay)
        engine = new DurableWorkflowEngine(
                repository,
                new SimpleStepExecutor(),
                new SimpleTransitionResolver(),
                null, // listeners
                synchronousExecutor
        );

        // Simple A -> B workflow
        RetryConfig retryConfig = new RetryConfig(3, RetryConfig.BackoffType.FIXED, 10, 10, 2.0, List.of("java.lang.RuntimeException"), true);
        WorkflowStep a = new WorkflowStep("A", "Step A", StepType.TASK, Collections.emptyMap(), null, retryConfig, null, null);
        WorkflowStep b = new WorkflowStep("B", "Step B", StepType.TASK, Collections.emptyMap(), null, retryConfig, null, List.of("A"));

        definition = new WorkflowDefinition(
                "Durable Workflow",
                1,
                List.of(a, b),
                Collections.emptyList(),
                "A"
        );
    }

    @AfterEach
    void tearDown() {
        // No cleanup needed for in-memory repo
    }

    // Helper method to drive execution until terminal state
    private void waitForTerminalState(WorkflowDefinition definition, WorkflowExecution execution) {
        long deadline = System.currentTimeMillis() + 5000;
        while (System.currentTimeMillis() < deadline) {
            engine.executeNextStep(definition, execution);
            WorkflowExecution current = repository.findWorkflowExecution(execution.getExecutionId()).orElse(execution);
            if (current.getStatus() == WorkflowStatus.COMPLETED || 
                current.getStatus() == WorkflowStatus.FAILED || 
                current.getStatus() == WorkflowStatus.CANCELLED) {
                return;
            }
            try { Thread.sleep(10); } catch (InterruptedException e) {}
        }
    }

    @Test
    void execute_persistsStateAtEachStep() {
        WorkflowExecution execution = engine.start(definition);
        String executionId = execution.getExecutionId();

        // Check initial persistence
        Optional<WorkflowExecution> persisted = repository.findWorkflowExecution(executionId);
        assertTrue(persisted.isPresent());
        assertEquals(WorkflowStatus.CREATED, persisted.get().getStatus());

        // Execute until completion
        waitForTerminalState(definition, execution);
        
        persisted = repository.findWorkflowExecution(executionId);
        assertEquals(WorkflowStatus.COMPLETED, persisted.get().getStatus());

        List<StepExecution> stepExecutions = repository.findStepExecutions(executionId);
        assertEquals(2, stepExecutions.size());
        assertEquals(ExecutionStatus.COMPLETED, stepExecutions.get(0).getStatus());
        assertEquals(ExecutionStatus.COMPLETED, stepExecutions.get(1).getStatus());
    }

    @Test
    void execute_setsCompletedAtTimestamps() {
        WorkflowExecution execution = engine.start(definition);
        
        // Execute all steps
        waitForTerminalState(definition, execution);

        WorkflowExecution completed = repository.findWorkflowExecution(execution.getExecutionId()).orElseThrow();
        assertEquals(WorkflowStatus.COMPLETED, completed.getStatus());
        assertNotNull(completed.getCompletedAt(), "Workflow completedAt should be set");
        assertFalse(completed.getCompletedAt().isBefore(completed.getStartedAt()));

        List<StepExecution> steps = repository.findStepExecutions(execution.getExecutionId());
        for (StepExecution se : steps) {
            assertNotNull(se.getCompletedAt(), "Step completedAt should be set for " + se.getStepId());
            assertFalse(se.getCompletedAt().isBefore(se.getStartedAt()));
        }
    }

    @Test
    void execute_retriesOnFailure() {
        WorkflowStep retryStep = new WorkflowStep("A", "Step A", StepType.TASK, Collections.emptyMap(), null, new RetryConfig(2, RetryConfig.BackoffType.FIXED, 1000, 1000, 2.0, List.of("java.lang.RuntimeException"), true), null, null);
        WorkflowDefinition retryDef = new WorkflowDefinition("RetryWorkflow", 1, List.of(retryStep), Collections.emptyList(), "A");
        
        StepExecutor failingExecutor = new StepExecutor() {
             int calls = 0;
             @Override
             public StepResult execute(WorkflowStep step, StepContext context, Object executionContext) {
                 calls++;
                 return StepResult.failure("Error");
             }
        };

        engine = new DurableWorkflowEngine(
                repository,
                failingExecutor,
                new SimpleTransitionResolver(),
                null,
                synchronousExecutor
        );
        
        WorkflowExecution execution = engine.start(retryDef);
        
        // Use helper to drive until terminal state or deadline
        waitForTerminalState(retryDef, execution);

        WorkflowExecution persisted = repository.findWorkflowExecution(execution.getExecutionId()).get();
        assertEquals(WorkflowStatus.FAILED, persisted.getStatus());
        assertEquals(2, repository.findStepExecutions(execution.getExecutionId()).get(0).getAttemptCount());
    }

    @Test
    void execute_failsWorkflowAfterMaxRetries() throws InterruptedException {
        // Executor that always fails
        StepExecutor failingExecutor = (step, context, executionContext) -> {
            throw new RuntimeException("Permanent failure");
        };

        engine = new DurableWorkflowEngine(
                repository,
                failingExecutor,
                new SimpleTransitionResolver(),
                null,
                synchronousExecutor
        );

        // Use a definition with maxAttempts = 2
        RetryConfig retryConfig = new RetryConfig(2, RetryConfig.BackoffType.FIXED, 10, 10, 2.0, List.of("java.lang.RuntimeException"), true);
        WorkflowStep a = new WorkflowStep("A", "Step A", StepType.TASK, Collections.emptyMap(), null, retryConfig, null, null);
        WorkflowDefinition customDef = new WorkflowDefinition("MaxRetryDef", 1, List.of(a), Collections.emptyList(), "A");

        WorkflowExecution execution = engine.start(customDef);

        // Use helper
        waitForTerminalState(customDef, execution);

        // After 2 attempts, workflow should be FAILED
        WorkflowExecution latest = repository.findWorkflowExecution(execution.getExecutionId()).orElseThrow();
        assertEquals(WorkflowStatus.FAILED, latest.getStatus());
        assertNotNull(latest.getCompletedAt());
    }

    @Test
    void execute_respectsNonRetryableErrors() {
        // Executor that fails with a non-retryable error
        StepExecutor failingExecutor = (step, context, executionContext) -> {
            throw new RuntimeException("CRITICAL_ERROR");
        };

        // Retry config that only retries on IllegalArgumentException
        RetryConfig retryConfig = new RetryConfig(3, RetryConfig.BackoffType.FIXED, 10, 10, 2.0, List.of("java.lang.IllegalArgumentException"), true);
        WorkflowStep a = new WorkflowStep("A", "Step A", StepType.TASK, Collections.emptyMap(), null, retryConfig, null, null);
        WorkflowDefinition customDef = new WorkflowDefinition("NonRetryDef", 1, List.of(a), Collections.emptyList(), "A");

        engine = new DurableWorkflowEngine(
                repository,
                failingExecutor,
                new SimpleTransitionResolver(),
                null,
                synchronousExecutor
        );

        WorkflowExecution execution = engine.start(customDef);

        // Use helper
        waitForTerminalState(customDef, execution);

        WorkflowExecution latest = repository.findWorkflowExecution(execution.getExecutionId()).orElseThrow();
        assertEquals(WorkflowStatus.FAILED, latest.getStatus());
        
        List<StepExecution> steps = repository.findStepExecutions(execution.getExecutionId());
        // It might create a failed step execution
        assertFalse(steps.isEmpty());
        assertNull(steps.get(0).getRetryAt(), "Should not schedule retry for non-retryable error");
    }

    @Test
    void resume_recoversExecutionFromLastPersistedStep() {
        WorkflowExecution execution = engine.start(definition);
        String executionId = execution.getExecutionId();

        // Execute first step successfully
        engine.executeNextStep(definition, execution);
        engine.executeNextStep(definition, execution);

        // Verify it moved to the next step
        WorkflowExecution state = repository.findWorkflowExecution(executionId).orElseThrow();
        String secondStepId = definition.getSteps().get(1).getStepId();
        assertEquals(secondStepId, state.getCurrentStepId());

        // Create a new engine instance to simulate "restart"
        DurableWorkflowEngine newEngine = new DurableWorkflowEngine(
                repository,
                new SimpleStepExecutor(),
                new SimpleTransitionResolver(),
                null,
                synchronousExecutor
        );

        // Resume execution and wait for completion
        long deadline = System.currentTimeMillis() + 5000;
        while (System.currentTimeMillis() < deadline) {
            newEngine.executeNextStep(definition, state);
            WorkflowExecution current = repository.findWorkflowExecution(executionId).orElseThrow();
            if (current.getStatus() == WorkflowStatus.COMPLETED) {
                break;
            }
            try { Thread.sleep(10); } catch (InterruptedException e) {}
            state = current;
        }

        WorkflowExecution finalState = repository.findWorkflowExecution(executionId).orElseThrow();
        assertEquals(WorkflowStatus.COMPLETED, finalState.getStatus());
    }
}
