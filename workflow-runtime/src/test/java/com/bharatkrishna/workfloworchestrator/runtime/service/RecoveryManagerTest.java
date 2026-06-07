package com.bharatkrishna.workfloworchestrator.runtime.service;

import com.bharatkrishna.workfloworchestrator.core.engine.registry.WorkflowRegistry;
import com.bharatkrishna.workfloworchestrator.core.executor.impl.SimpleStepExecutor;
import com.bharatkrishna.workfloworchestrator.core.engine.retry.impl.FixedIntervalRetryPolicy;
import com.bharatkrishna.workfloworchestrator.core.engine.transition.impl.SimpleTransitionResolver;
import com.bharatkrishna.workfloworchestrator.core.engine.validation.WorkflowValidator;
import com.bharatkrishna.workfloworchestrator.core.model.*;
import com.bharatkrishna.workfloworchestrator.core.model.enums.StepType;
import com.bharatkrishna.workfloworchestrator.core.model.enums.WorkflowStatus;
import com.bharatkrishna.workfloworchestrator.runtime.repository.ExecutionRepository;
import com.bharatkrishna.workfloworchestrator.runtime.repository.impl.InMemoryExecutionRepository;
import com.bharatkrishna.workfloworchestrator.runtime.model.WorkflowExecution;
import com.bharatkrishna.workfloworchestrator.runtime.model.StepExecution;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class RecoveryManagerTest {

    private ExecutionRepository repository;
    private DurableWorkflowEngine engine;
    private WorkflowRegistry registry;
    private RecoveryManager recoveryManager;
    private WorkflowDefinition definition;
    private java.util.concurrent.ExecutorService synchronousExecutor;

    @BeforeEach
    void setUp() {
        repository = new InMemoryExecutionRepository();
        registry = new WorkflowRegistry();
        
        synchronousExecutor = new java.util.concurrent.AbstractExecutorService() {
            private boolean shutdown = false;
            public void shutdown() { shutdown = true; }
            public List<Runnable> shutdownNow() { shutdown = true; return java.util.Collections.emptyList(); }
            public boolean isShutdown() { return shutdown; }
            public boolean isTerminated() { return shutdown; }
            public boolean awaitTermination(long timeout, java.util.concurrent.TimeUnit unit) { return true; }
            public void execute(Runnable command) { command.run(); }
        };
        
        engine = new DurableWorkflowEngine(
                repository,
                new SimpleStepExecutor(),
                new SimpleTransitionResolver(),
                null,
                synchronousExecutor
        );

        recoveryManager = new RecoveryManager(engine, repository, registry);

        // Define a simple workflow
        WorkflowStep step1 = new WorkflowStep("Step1", "Step 1", StepType.TASK);
        WorkflowStep step2 = new WorkflowStep("Step2", "Step 2", StepType.TASK);
        StepTransition t1 = new StepTransition("Step1", "Step2");
        
        definition = new WorkflowDefinition(
                "RecoveryWorkflow",
                List.of(step1, step2),
                List.of(t1),
                "Step1"
        );
        
        registry.register(definition);
    }

    @AfterEach
    void tearDown() {
        // No cleanup needed
    }

    @Test
    void recoverAll_resumesInterruptedWorkflows() {
        // 1. Manually insert a RUNNING workflow into the DB (simulating a crash mid-execution)
        WorkflowExecution execution = new WorkflowExecution(definition.getName(), 1, "Step2");
        execution.setStatus(WorkflowStatus.RUNNING);
        repository.saveWorkflowExecution(execution);
        
        String executionId = execution.getExecutionId();

        // 2. Run recovery
        recoveryManager.recoverAll();
        
        // Loop until completed
        long deadline = System.currentTimeMillis() + 5000;
        while (System.currentTimeMillis() < deadline) {
             WorkflowExecution current = repository.findWorkflowExecution(executionId).orElseThrow();
             if (current.getStatus() == WorkflowStatus.COMPLETED) break;
             recoveryManager.recoverAll();
             try { Thread.sleep(10); } catch (InterruptedException e) {}
        }

        // 3. Verify it reached COMPLETED status
        WorkflowExecution recovered = repository.findWorkflowExecution(executionId).orElseThrow();
        assertEquals(WorkflowStatus.COMPLETED, recovered.getStatus());
        
        // Verify Step2 was executed and persisted
        List<StepExecution> steps = repository.findStepExecutions(executionId);
        assertTrue(steps.stream().anyMatch(s -> s.getStepId().equals("Step2")));
    }

    @Test
    void recoverAll_skipsWorkflowsMissingInRegistry() {
        // 1. Insert a workflow whose definition is NOT in the registry
        WorkflowExecution execution = new WorkflowExecution("UnknownWorkflow", 1, "SomeStep");
        execution.setStatus(WorkflowStatus.RUNNING);
        repository.saveWorkflowExecution(execution);
        
        // 2. Run recovery (should log error but not crash)
        assertDoesNotThrow(() -> recoveryManager.recoverAll());

        // 3. Verify it is still RUNNING (no progress made)
        WorkflowExecution recovered = repository.findWorkflowExecution(execution.getExecutionId()).orElseThrow();
        assertEquals(WorkflowStatus.RUNNING, recovered.getStatus());
    }
}
