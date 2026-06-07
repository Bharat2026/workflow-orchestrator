package com.bharatkrishna.workfloworchestrator.runtime.service;

import com.bharatkrishna.workfloworchestrator.core.model.WorkflowDefinition;
import com.bharatkrishna.workfloworchestrator.core.model.WorkflowStep;
import com.bharatkrishna.workfloworchestrator.core.model.enums.ExecutionStatus;
import com.bharatkrishna.workfloworchestrator.core.model.enums.WorkflowStatus;
import com.bharatkrishna.workfloworchestrator.core.executor.impl.SimpleStepExecutor;
import com.bharatkrishna.workfloworchestrator.core.engine.transition.impl.SimpleTransitionResolver;
import com.bharatkrishna.workfloworchestrator.runtime.model.WorkflowExecution;
import com.bharatkrishna.workfloworchestrator.runtime.model.StepExecution;
import com.bharatkrishna.workfloworchestrator.runtime.repository.impl.InMemoryExecutionRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

class DurableWorkflowEngineDagTest {

    private DurableWorkflowEngine engine;
    private InMemoryExecutionRepository repository;

    private java.util.concurrent.ExecutorService synchronousExecutor;

    @BeforeEach
    void setUp() {
        repository = new InMemoryExecutionRepository();
        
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
                new ArrayList<>(),
                synchronousExecutor
        );
    }

    @Test
    void testDiamondDagExecution() throws InterruptedException {
        // Define Diamond DAG: Start -> A -> B, A -> C, B -> D, C -> D
        WorkflowStep stepA = createStep("A", null);
        WorkflowStep stepB = createStep("B", List.of("A"));
        WorkflowStep stepC = createStep("C", List.of("A"));
        WorkflowStep stepD = createStep("D", List.of("B", "C"));

        WorkflowDefinition definition = new WorkflowDefinition(
                "DiamondWorkflow",
                1,
                List.of(stepA, stepB, stepC, stepD),
                new ArrayList<>(), // No transitions needed if using dependsOn
                null // startStepId can be null for DAG if auto-detected
        );

        WorkflowExecution execution = engine.start(definition);

        // Drive execution until completion or timeout
        long deadline = System.currentTimeMillis() + 5000;
        WorkflowExecution finalState = null;
        
        while (System.currentTimeMillis() < deadline) {
            engine.executeNextStep(definition, execution);
            
            Optional<WorkflowExecution> currentOpt = repository.findWorkflowExecution(execution.getExecutionId());
            if (currentOpt.isPresent()) {
                WorkflowExecution current = currentOpt.get();
                if (current.getStatus() == WorkflowStatus.COMPLETED || current.getStatus() == WorkflowStatus.FAILED) {
                    finalState = current;
                    break;
                }
            }
            Thread.sleep(10);
        }

        assertNotNull(finalState, "Workflow did not complete in time");
        assertEquals(WorkflowStatus.COMPLETED, finalState.getStatus());
        
        // Verify all steps executed
        List<StepExecution> steps = finalState.getStepExecutions();
        assertEquals(4, steps.size());
        
        StepExecution execA = findStep(steps, "A");
        StepExecution execB = findStep(steps, "B");
        StepExecution execC = findStep(steps, "C");
        StepExecution execD = findStep(steps, "D");

        assertEquals(ExecutionStatus.COMPLETED, execA.getStatus());
        assertEquals(ExecutionStatus.COMPLETED, execB.getStatus());
        assertEquals(ExecutionStatus.COMPLETED, execC.getStatus());
        assertEquals(ExecutionStatus.COMPLETED, execD.getStatus());

        // Verify order
        // A must complete before B and C start
        assertTrue(execA.getCompletedAt().isBefore(execB.getStartedAt()) || execA.getCompletedAt().equals(execB.getStartedAt()));
        assertTrue(execA.getCompletedAt().isBefore(execC.getStartedAt()) || execA.getCompletedAt().equals(execC.getStartedAt()));
        
        // B and C must complete before D starts
        assertTrue(execB.getCompletedAt().isBefore(execD.getStartedAt()) || execB.getCompletedAt().equals(execD.getStartedAt()));
        assertTrue(execC.getCompletedAt().isBefore(execD.getStartedAt()) || execC.getCompletedAt().equals(execD.getStartedAt()));
    }

    private WorkflowStep createStep(String id, List<String> dependsOn) {
        return new WorkflowStep(id, id, "TASK", null, null, null, null, dependsOn);
    }
    
    private StepExecution findStep(List<StepExecution> steps, String id) {
        return steps.stream()
                .filter(s -> s.getStepId().equals(id))
                .findFirst()
                .orElseThrow(() -> new AssertionError("Step " + id + " not executed"));
    }
}
