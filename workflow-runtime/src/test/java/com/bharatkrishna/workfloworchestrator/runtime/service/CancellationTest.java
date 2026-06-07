package com.bharatkrishna.workfloworchestrator.runtime.service;

import com.bharatkrishna.workfloworchestrator.core.context.StepContext;
import com.bharatkrishna.workfloworchestrator.core.context.StepResult;
import com.bharatkrishna.workfloworchestrator.core.engine.retry.RetryPolicy;
import com.bharatkrishna.workfloworchestrator.core.engine.retry.impl.FixedIntervalRetryPolicy;
import com.bharatkrishna.workfloworchestrator.core.engine.transition.TransitionResolver;
import com.bharatkrishna.workfloworchestrator.core.engine.validation.WorkflowValidator;
import com.bharatkrishna.workfloworchestrator.core.executor.StepExecutor;
import com.bharatkrishna.workfloworchestrator.core.model.WorkflowDefinition;
import com.bharatkrishna.workfloworchestrator.core.model.WorkflowStep;
import com.bharatkrishna.workfloworchestrator.core.model.enums.ExecutionStatus;
import com.bharatkrishna.workfloworchestrator.core.model.enums.StepType;
import com.bharatkrishna.workfloworchestrator.core.model.enums.WorkflowStatus;
import com.bharatkrishna.workfloworchestrator.runtime.model.StepExecution;
import com.bharatkrishna.workfloworchestrator.runtime.model.WorkflowExecution;
import com.bharatkrishna.workfloworchestrator.runtime.repository.ExecutionRepository;
import com.bharatkrishna.workfloworchestrator.runtime.repository.impl.InMemoryExecutionRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

public class CancellationTest {

    private DurableWorkflowEngine engine;
    private ExecutionRepository repository;
    private TestStepExecutor stepExecutor;
    private TestExecutionEventListener listener;
    private java.util.concurrent.ExecutorService synchronousExecutor;

    @BeforeEach
    public void setup() {
        repository = new InMemoryExecutionRepository();
        stepExecutor = new TestStepExecutor();
        listener = new TestExecutionEventListener();
        
        synchronousExecutor = new java.util.concurrent.AbstractExecutorService() {
            private boolean shutdown = false;
            public void shutdown() { shutdown = true; }
            public List<Runnable> shutdownNow() { shutdown = true; return java.util.Collections.emptyList(); }
            public boolean isShutdown() { return shutdown; }
            public boolean isTerminated() { return shutdown; }
            public boolean awaitTermination(long timeout, java.util.concurrent.TimeUnit unit) { return true; }
            public void execute(Runnable command) { command.run(); }
        };
        
        TransitionResolver transitionResolver = (step, context, definition) -> {
            // Simple linear transition: step-1 -> step-2 -> null
            if (step.getStepId().equals("step-1")) return "step-2";
            return null;
        };
        
        WorkflowValidator validator = new WorkflowValidator();
        RetryPolicy retryPolicy = new FixedIntervalRetryPolicy(3, Duration.ofSeconds(1));

        engine = new DurableWorkflowEngine(
                repository,
                stepExecutor,
                transitionResolver,
                new ArrayList<>(),
                synchronousExecutor
        );
        
        engine.addEventListener(listener);
    }

    @Test
    public void testCancelRunningWorkflow() {
        // 1. Define Workflow
        WorkflowStep step1 = new WorkflowStep("step-1", "Step 1", StepType.TASK);
        WorkflowStep step2 = new WorkflowStep("step-2", "Step 2", StepType.TASK, java.util.Collections.emptyMap(), null, null, null, List.of("step-1"));
        WorkflowDefinition definition = new WorkflowDefinition("cancel-test-wf", List.of(step1, step2), List.of(), "step-1");

        // 2. Start Workflow
        WorkflowExecution execution = engine.start(definition);
        assertEquals(WorkflowStatus.CREATED, execution.getStatus());

        // 3. Execute Step 1 (Transitions to RUNNING)
        stepExecutor.setResult(StepResult.success(Map.of("out", "val")));
        
        // Loop until step-2 is reached
        long deadline = System.currentTimeMillis() + 5000;
        WorkflowExecution runningExecution = null;
        while (System.currentTimeMillis() < deadline) {
             engine.executeNextStep(definition, execution);
             runningExecution = repository.findWorkflowExecution(execution.getExecutionId()).get();
             if (runningExecution.getStatus() == WorkflowStatus.RUNNING && "step-2".equals(runningExecution.getCurrentStepId())) {
                 break;
             }
             try { Thread.sleep(10); } catch (InterruptedException e) {}
        }
        
        // Reload execution to check status
        runningExecution = repository.findWorkflowExecution(execution.getExecutionId()).get();
        assertEquals(WorkflowStatus.RUNNING, runningExecution.getStatus());
        assertEquals("step-2", runningExecution.getCurrentStepId());
        
        // 4. Cancel Workflow
        engine.cancel(execution.getExecutionId());
        
        // 5. Verify Cancelled Status
        WorkflowExecution cancelledExecution = repository.findWorkflowExecution(execution.getExecutionId()).get();
        assertEquals(WorkflowStatus.CANCELLED, cancelledExecution.getStatus());
        assertNotNull(cancelledExecution.getCompletedAt());
        
        // Verify Listener
        assertTrue(listener.cancelledCalled.get());

        // 6. Try to execute next step -> Should do nothing
        stepExecutor.reset();
        
        engine.executeNextStep(definition, cancelledExecution);
        
        assertEquals(0, stepExecutor.executionCount.get());
        
        // Status should remain CANCELLED
        WorkflowExecution finalExecution = repository.findWorkflowExecution(execution.getExecutionId()).get();
        assertEquals(WorkflowStatus.CANCELLED, finalExecution.getStatus());
    }

    @Test
    public void testCancelCompletedWorkflowThrowsException() {
        // 1. Define & Start
        WorkflowStep step1 = new WorkflowStep("step-1", "Step 1", StepType.TASK);
        WorkflowDefinition definition = new WorkflowDefinition("completed-cancel-test", List.of(step1), List.of(), "step-1");
        WorkflowExecution execution = engine.start(definition);
        
        stepExecutor.setResult(StepResult.success(Map.of()));
        
        // Loop until completed
        long deadline = System.currentTimeMillis() + 5000;
        while (System.currentTimeMillis() < deadline) {
             engine.executeNextStep(definition, execution);
             WorkflowExecution current = repository.findWorkflowExecution(execution.getExecutionId()).get();
             if (current.getStatus() == WorkflowStatus.COMPLETED) break;
             try { Thread.sleep(10); } catch (InterruptedException e) {}
        }

        // Reload to ensure it's completed
        WorkflowExecution completed = repository.findWorkflowExecution(execution.getExecutionId()).get();
        assertEquals(WorkflowStatus.COMPLETED, completed.getStatus());
        
        // 2. Try to Cancel -> Should throw
        assertThrows(IllegalStateException.class, () -> engine.cancel(execution.getExecutionId()));
    }

    @Test
    public void testIdempotentCancel() {
        // 1. Start & Cancel
        WorkflowStep step1 = new WorkflowStep("step-1", "Step 1", StepType.TASK);
        WorkflowDefinition definition = new WorkflowDefinition("idempotent-test", List.of(step1), List.of(), "step-1");
        WorkflowExecution execution = engine.start(definition);
        
        engine.cancel(execution.getExecutionId());
        
        // 2. Cancel Again -> Should not throw
        assertDoesNotThrow(() -> {
            engine.cancel(execution.getExecutionId());
        });
        
        // Verify listener called only once
        assertEquals(1, listener.cancelledCount.get());
    }

    // --- Mocks ---

    static class TestStepExecutor implements StepExecutor {
        StepResult nextResult;
        AtomicInteger executionCount = new AtomicInteger(0);

        void setResult(StepResult result) {
            this.nextResult = result;
        }

        void reset() {
            executionCount.set(0);
        }

        @Override
        public StepResult execute(WorkflowStep step, StepContext context, Object executionContext) {
            executionCount.incrementAndGet();
            if (nextResult == null) {
                return StepResult.success(Map.of());
            }
            return nextResult;
        }
    }

    static class TestExecutionEventListener implements ExecutionEventListener {
        AtomicBoolean cancelledCalled = new AtomicBoolean(false);
        AtomicInteger cancelledCount = new AtomicInteger(0);

        @Override
        public void onWorkflowStarted(WorkflowExecution execution) {}

        @Override
        public void onWorkflowCompleted(WorkflowExecution execution) {}

        @Override
        public void onWorkflowFailed(WorkflowExecution execution, String reason) {}

        @Override
        public void onWorkflowCancelled(WorkflowExecution execution) {
            cancelledCalled.set(true);
            cancelledCount.incrementAndGet();
        }

        @Override
        public void onStepStarted(StepExecution stepExecution) {}

        @Override
        public void onStepCompleted(StepExecution stepExecution) {}

        @Override
        public void onStepFailed(StepExecution stepExecution, String reason) {}

        @Override
        public void onStepRetry(StepExecution stepExecution, int attemptCount) {}
    }
}
