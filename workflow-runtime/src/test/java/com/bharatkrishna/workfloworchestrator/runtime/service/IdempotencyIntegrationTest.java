package com.bharatkrishna.workfloworchestrator.runtime.service;

import com.bharatkrishna.workfloworchestrator.core.context.StepResult;
import com.bharatkrishna.workfloworchestrator.core.engine.retry.impl.FixedIntervalRetryPolicy;
import com.bharatkrishna.workfloworchestrator.core.engine.transition.impl.SimpleTransitionResolver;
import com.bharatkrishna.workfloworchestrator.core.engine.validation.WorkflowValidator;
import com.bharatkrishna.workfloworchestrator.core.executor.StepExecutor;
import com.bharatkrishna.workfloworchestrator.core.model.StepTransition;
import com.bharatkrishna.workfloworchestrator.core.model.TransitionCondition;
import com.bharatkrishna.workfloworchestrator.core.model.WorkflowDefinition;
import com.bharatkrishna.workfloworchestrator.core.model.WorkflowStep;
import com.bharatkrishna.workfloworchestrator.core.model.enums.ExecutionStatus;
import com.bharatkrishna.workfloworchestrator.core.model.enums.StepType;
import com.bharatkrishna.workfloworchestrator.core.model.enums.WorkflowStatus;
import com.bharatkrishna.workfloworchestrator.infrastructure.persistence.JdbcExecutionRepository;
import com.bharatkrishna.workfloworchestrator.runtime.model.StepExecution;
import com.bharatkrishna.workfloworchestrator.runtime.model.WorkflowExecution;
import com.bharatkrishna.workfloworchestrator.runtime.repository.ExecutionRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

public class IdempotencyIntegrationTest {

    private ExecutionRepository repository;
    private DurableWorkflowEngine engine;
    private StepExecutor stepExecutor;
    private WorkflowDefinition definition;
    private AtomicInteger executionCount;
    private List<String> executedSteps;
    private java.util.concurrent.ExecutorService synchronousExecutor;

    @BeforeEach
    void setUp() {
        // Use a unique in-memory DB for each test run to ensure clean state
        String dbUrl = "jdbc:h2:mem:idempotency_test_" + System.currentTimeMillis() + ";DB_CLOSE_DELAY=-1";
        repository = new JdbcExecutionRepository(dbUrl, "sa", "");
        
        synchronousExecutor = new java.util.concurrent.AbstractExecutorService() {
            private boolean shutdown = false;
            public void shutdown() { shutdown = true; }
            public List<Runnable> shutdownNow() { shutdown = true; return Collections.emptyList(); }
            public boolean isShutdown() { return shutdown; }
            public boolean isTerminated() { return shutdown; }
            public boolean awaitTermination(long timeout, java.util.concurrent.TimeUnit unit) { return true; }
            public void execute(Runnable command) { command.run(); }
        };

        executionCount = new AtomicInteger(0);
        executedSteps = new ArrayList<>();
        stepExecutor = (step, context, executionContext) -> {
            executedSteps.add(step.getStepId());
            executionCount.incrementAndGet();
            return StepResult.success(Collections.emptyMap());
        };

        engine = new DurableWorkflowEngine(
                repository,
                stepExecutor,
                new SimpleTransitionResolver(),
                new ArrayList<>(),
                synchronousExecutor
        );

        // Define a simple workflow
        WorkflowStep step1 = new WorkflowStep("step-1", "Step 1", StepType.TASK, Collections.emptyMap(), Collections.emptyList(), null);
        WorkflowStep step2 = new WorkflowStep("step-2", "Step 2", StepType.TASK, Collections.emptyMap(), Collections.emptyList(), null, null, List.of("step-1"));
        
        // V3 DAG relies on dependsOn, not explicit transitions
        // But for compatibility, we might keep transitions if engine uses them?
        // Engine uses DagHelper which uses dependsOn OR transitions.
        // Let's use dependsOn for V3 correctness.
        
        definition = new WorkflowDefinition(
                "idempotent-workflow",
                1,
                List.of(step1, step2),
                Collections.emptyList(),
                "step-1"
        );
    }

    @Test
    void start_withDuplicateIdempotencyKey_returnsSameExecution() {
        String key = "unique-key-123";

        // First call
        WorkflowExecution execution1 = engine.start(definition, key);
        assertNotNull(execution1);
        assertEquals(key, execution1.getIdempotencyKey());

        // Second call with same key
        WorkflowExecution execution2 = engine.start(definition, key);
        assertNotNull(execution2);
        
        // Assertions
        assertEquals(execution1.getExecutionId(), execution2.getExecutionId());
        assertEquals(execution1.getWorkflowId(), execution2.getWorkflowId());
        
        // Verify only one execution exists in DB
        List<WorkflowExecution> all = repository.findAllExecutions();
        assertEquals(1, all.size());
    }

    @Test
    void executeNextStep_skipsCompletedSteps_forReentrancy() {
        // Start workflow without idempotency key for this test
        WorkflowExecution execution = engine.start(definition);
        String executionId = execution.getExecutionId();

        // 1. Manually mark step-1 as COMPLETED in the repository (simulating a crash after success but before next step transition)
        StepExecution step1Exec = new StepExecution("step-1", executionId);
        step1Exec.setStatus(ExecutionStatus.COMPLETED);
        step1Exec.setCompletedAt(java.time.Instant.now());
        repository.saveStepExecution(step1Exec);
        
        // IMPORTANT: We must also update the workflow execution to remove step-1 from activeStepIds,
        // otherwise the engine thinks it's still running and won't complete the workflow.
        // In a real scenario, the previous transaction would have done this.
        WorkflowExecution currentExec = repository.findWorkflowExecution(executionId).get();
        currentExec.removeActiveStepId("step-1");
        repository.saveWorkflowExecution(currentExec);

        // Reset execution count to ensure we don't count previous executions (though start doesn't execute steps)
        executionCount.set(0);
        executedSteps.clear();

        // 2. Call executeNextStep
        // This should detect step-1 is COMPLETED, advance to step-2, and execute step-2
        engine.executeNextStep(definition, execution);

        // 3. Verify step-1 was NOT executed
        assertFalse(executedSteps.contains("step-1"), "Should not execute step-1 if it is already completed");
        
        // 4. Verify step-2 WAS executed (V3 engine advances and executes in same tick)
        assertTrue(executedSteps.contains("step-2"), "Should execute step-2 as it becomes executable");
        assertEquals(1, executionCount.get());

        // Tick 2: Detect completion of step-2 and complete workflow
        engine.executeNextStep(definition, execution);
        
        // Loop just in case
        long deadline = System.currentTimeMillis() + 5000;
        while (System.currentTimeMillis() < deadline) {
             WorkflowExecution current = repository.findWorkflowExecution(executionId).orElseThrow();
             if (current.getStatus() == WorkflowStatus.COMPLETED) break;
             engine.executeNextStep(definition, execution);
             try { Thread.sleep(10); } catch (InterruptedException e) {}
        }

        // 5. Verify workflow state
        WorkflowExecution updated = repository.findWorkflowExecution(executionId).orElseThrow();
        // currentStepId might be null or last started? V3 doesn't rely heavily on currentStepId.
        // But let's check status.
        // Since step-2 executed and succeeded (simple executor), workflow might be COMPLETED.
        assertEquals(WorkflowStatus.COMPLETED, updated.getStatus());
    }
}
