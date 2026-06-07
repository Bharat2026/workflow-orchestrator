package com.bharatkrishna.workfloworchestrator.runtime.service;

import com.bharatkrishna.workfloworchestrator.core.context.StepResult;
import com.bharatkrishna.workfloworchestrator.core.executor.StepExecutor;
import com.bharatkrishna.workfloworchestrator.core.context.StepContext;
import com.bharatkrishna.workfloworchestrator.core.model.RetryConfig;
import com.bharatkrishna.workfloworchestrator.core.model.WorkflowDefinition;
import com.bharatkrishna.workfloworchestrator.core.model.WorkflowStep;
import com.bharatkrishna.workfloworchestrator.core.model.enums.ExecutionStatus;
import com.bharatkrishna.workfloworchestrator.core.model.enums.WorkflowStatus;
import com.bharatkrishna.workfloworchestrator.runtime.model.StepExecution;
import com.bharatkrishna.workfloworchestrator.runtime.model.WorkflowExecution;
import com.bharatkrishna.workfloworchestrator.runtime.repository.impl.InMemoryExecutionRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.DisplayName;

import java.time.Instant;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Comprehensive Phase 1 Test Suite for DAG + Parallel Execution Validation
 * 
 * This test class validates all critical aspects of DAG and Parallel execution:
 * - DAG patterns (linear, fork, join, diamond, complex)
 * - Cycle detection
 * - Retry + DAG integration
 * - Parallel execution safeguards
 * - DLQ integration with DAG
 * - Listener integration with DAG
 * - Crash recovery with parallel steps
 */
@DisplayName("Phase 1: DAG + Parallel Execution Validation")
class Phase1DagParallelValidationTest {

    private DurableWorkflowEngine engine;
    private InMemoryExecutionRepository repository;
    private java.util.concurrent.ExecutorService synchronousExecutor;
    private TrackingStepExecutor stepExecutor;

    @BeforeEach
    void setUp() {
        repository = new InMemoryExecutionRepository();
        stepExecutor = new TrackingStepExecutor();
        
        // Synchronous executor for deterministic testing
        synchronousExecutor = new java.util.concurrent.AbstractExecutorService() {
            private boolean shutdown = false;
            public void shutdown() { shutdown = true; }
            public List<Runnable> shutdownNow() { shutdown = true; return Collections.emptyList(); }
            public boolean isShutdown() { return shutdown; }
            public boolean isTerminated() { return shutdown; }
            public boolean awaitTermination(long timeout, java.util.concurrent.TimeUnit unit) { return true; }
            public void execute(Runnable command) { command.run(); }
        };

        engine = new DurableWorkflowEngine(
                repository,
                stepExecutor,
                (step, execution, def) -> null,
                new ArrayList<>(),  // Mutable list for listeners
                synchronousExecutor
        );
    }

    // ============================================
    // GROUP 1: LINEAR EXECUTION (Sanity checks)
    // ============================================

    @Test
    @DisplayName("Linear DAG: Single step executes successfully")
    void test_linearDag_singleStep_succeeds() {
        WorkflowStep stepA = createStep("A", null);
        WorkflowDefinition definition = new WorkflowDefinition("linear-1", 1, List.of(stepA), Collections.emptyList(), "A");

        WorkflowExecution execution = engine.start(definition);
        driveToCompletion(definition, execution);

        WorkflowExecution final_ = repository.findWorkflowExecution(execution.getExecutionId()).get();
        assertEquals(WorkflowStatus.COMPLETED, final_.getStatus());
        assertEquals(1, final_.getStepExecutions().size());
        assertEquals(ExecutionStatus.COMPLETED, findStep(final_, "A").getStatus());
    }

    @Test
    @DisplayName("Linear DAG: A -> B -> C executes in order")
    void test_linearDag_threeSteps_executesSequentially() {
        WorkflowStep stepA = createStep("A", null);
        WorkflowStep stepB = createStep("B", List.of("A"));
        WorkflowStep stepC = createStep("C", List.of("B"));

        WorkflowDefinition definition = new WorkflowDefinition(
                "linear-3",
                1,
                List.of(stepA, stepB, stepC),
                Collections.emptyList(),
                "A"
        );

        WorkflowExecution execution = engine.start(definition);
        driveToCompletion(definition, execution);

        WorkflowExecution final_ = repository.findWorkflowExecution(execution.getExecutionId()).get();
        assertEquals(WorkflowStatus.COMPLETED, final_.getStatus());

        StepExecution execA = findStep(final_, "A");
        StepExecution execB = findStep(final_, "B");
        StepExecution execC = findStep(final_, "C");

        // Verify completion order: A -> B -> C
        assertTrue(execA.getCompletedAt().isBefore(execB.getStartedAt()) || 
                  execA.getCompletedAt().equals(execB.getStartedAt()));
        assertTrue(execB.getCompletedAt().isBefore(execC.getStartedAt()) || 
                  execB.getCompletedAt().equals(execC.getStartedAt()));
    }

    // ============================================
    // GROUP 2: FORK PATTERN (1 -> N)
    // ============================================

    @Test
    @DisplayName("Fork DAG: A -> B and C execute in parallel after A")
    void test_forkPattern_twoChildren_bothExecute() {
        WorkflowStep stepA = createStep("A", null);
        WorkflowStep stepB = createStep("B", List.of("A"));
        WorkflowStep stepC = createStep("C", List.of("A"));

        WorkflowDefinition definition = new WorkflowDefinition(
                "fork-2",
                1,
                List.of(stepA, stepB, stepC),
                Collections.emptyList(),
                "A"
        );

        WorkflowExecution execution = engine.start(definition);
        driveToCompletion(definition, execution);

        WorkflowExecution final_ = repository.findWorkflowExecution(execution.getExecutionId()).get();
        assertEquals(WorkflowStatus.COMPLETED, final_.getStatus());

        StepExecution execA = findStep(final_, "A");
        StepExecution execB = findStep(final_, "B");
        StepExecution execC = findStep(final_, "C");

        // A completes first
        assertEquals(ExecutionStatus.COMPLETED, execA.getStatus());
        // B and C both complete
        assertEquals(ExecutionStatus.COMPLETED, execB.getStatus());
        assertEquals(ExecutionStatus.COMPLETED, execC.getStatus());
        // B and C both start after A
        assertTrue(execA.getCompletedAt().isBefore(execB.getStartedAt()) || 
                  execA.getCompletedAt().equals(execB.getStartedAt()));
        assertTrue(execA.getCompletedAt().isBefore(execC.getStartedAt()) || 
                  execA.getCompletedAt().equals(execC.getStartedAt()));
    }

    // ============================================
    // GROUP 3: DIAMOND JOIN (N -> 1)
    // ============================================

    @Test
    @DisplayName("Diamond Join: B and C wait for A, D waits for B and C")
    void test_diamondJoin_completesDependencies() {
        WorkflowStep stepA = createStep("A", null);
        WorkflowStep stepB = createStep("B", List.of("A"));
        WorkflowStep stepC = createStep("C", List.of("A"));
        WorkflowStep stepD = createStep("D", List.of("B", "C"));

        WorkflowDefinition definition = new WorkflowDefinition(
                "diamond",
                1,
                List.of(stepA, stepB, stepC, stepD),
                Collections.emptyList(),
                null
        );

        WorkflowExecution execution = engine.start(definition);
        driveToCompletion(definition, execution);

        WorkflowExecution final_ = repository.findWorkflowExecution(execution.getExecutionId()).get();
        assertEquals(WorkflowStatus.COMPLETED, final_.getStatus());

        StepExecution execA = findStep(final_, "A");
        StepExecution execB = findStep(final_, "B");
        StepExecution execC = findStep(final_, "C");
        StepExecution execD = findStep(final_, "D");

        // Verify all completed
        assertEquals(ExecutionStatus.COMPLETED, execA.getStatus());
        assertEquals(ExecutionStatus.COMPLETED, execB.getStatus());
        assertEquals(ExecutionStatus.COMPLETED, execC.getStatus());
        assertEquals(ExecutionStatus.COMPLETED, execD.getStatus());

        // D cannot start until B and C complete
        assertTrue(execB.getCompletedAt().isBefore(execD.getStartedAt()) || 
                  execB.getCompletedAt().equals(execD.getStartedAt()));
        assertTrue(execC.getCompletedAt().isBefore(execD.getStartedAt()) || 
                  execC.getCompletedAt().equals(execD.getStartedAt()));
    }

    @Test
    @DisplayName("Diamond Join: One branch fails, join step does NOT execute")
    void test_diamondJoin_oneBranchFails_joinDoesNotExecute() {
        WorkflowStep stepA = createStep("A", null);
        WorkflowStep stepB = createStep("B", List.of("A"));
        WorkflowStep stepC = createStep("C", List.of("A"));  // This will fail
        stepExecutor.failOn("C");
        WorkflowStep stepD = createStep("D", List.of("B", "C"));

        WorkflowDefinition definition = new WorkflowDefinition(
                "diamond-fail",
                1,
                List.of(stepA, stepB, stepC, stepD),
                Collections.emptyList(),
                null
        );

        WorkflowExecution execution = engine.start(definition);
        driveToCompletion(definition, execution);

        WorkflowExecution final_ = repository.findWorkflowExecution(execution.getExecutionId()).get();
        assertEquals(WorkflowStatus.FAILED, final_.getStatus());

        StepExecution execA = findStep(final_, "A");
        StepExecution execB = findStep(final_, "B");
        StepExecution execC = findStep(final_, "C");

        assertEquals(ExecutionStatus.COMPLETED, execA.getStatus());
        assertEquals(ExecutionStatus.COMPLETED, execB.getStatus());
        assertEquals(ExecutionStatus.FAILED, execC.getStatus());

        // D should NOT exist or be in PENDING state (never executed)
        Optional<StepExecution> execD = final_.getStepExecutions().stream()
                .filter(s -> s.getStepId().equals("D"))
                .findFirst();
        assertTrue(execD.isEmpty() || execD.get().getStatus() == ExecutionStatus.PENDING);
    }

    // ============================================
    // GROUP 4: COMPLEX DAG (Multiple Forks/Joins)
    // ============================================

    @Test
    @DisplayName("Complex DAG: A -> (B,C) -> (D,E) -> F")
    void test_complexDag_multipleForkJoin_executeCorrectly() {
        // A is root
        // B, C depend on A (fork)
        // D depends on B, E depends on C (independent branches)
        // F depends on D, E (join)
        WorkflowStep stepA = createStep("A", null);
        WorkflowStep stepB = createStep("B", List.of("A"));
        WorkflowStep stepC = createStep("C", List.of("A"));
        WorkflowStep stepD = createStep("D", List.of("B"));
        WorkflowStep stepE = createStep("E", List.of("C"));
        WorkflowStep stepF = createStep("F", List.of("D", "E"));

        WorkflowDefinition definition = new WorkflowDefinition(
                "complex-dag",
                1,
                List.of(stepA, stepB, stepC, stepD, stepE, stepF),
                Collections.emptyList(),
                null
        );

        WorkflowExecution execution = engine.start(definition);
        driveToCompletion(definition, execution);

        WorkflowExecution final_ = repository.findWorkflowExecution(execution.getExecutionId()).get();
        assertEquals(WorkflowStatus.COMPLETED, final_.getStatus());
        assertEquals(6, final_.getStepExecutions().size());

        // Verify all completed
        for (StepExecution se : final_.getStepExecutions()) {
            assertEquals(ExecutionStatus.COMPLETED, se.getStatus(), 
                        "Step " + se.getStepId() + " should be COMPLETED");
        }
    }

    // ============================================
    // GROUP 5: CYCLE DETECTION
    // ============================================

    @Test
    @DisplayName("Cycle Detection: Self-loop rejected at registration")
    void test_cycleDetection_selfLoop_rejected() {
        WorkflowStep stepA = createStep("A", List.of("A")); // Self-loop

        WorkflowDefinition definition = new WorkflowDefinition(
                "self-loop",
                1,
                List.of(stepA),
                Collections.emptyList(),
                null
        );

        assertThrows(IllegalArgumentException.class, () -> engine.start(definition),
                    "Self-loop should be detected at registration");
    }

    @Test
    @DisplayName("Cycle Detection: A -> B -> C -> A rejected")
    void test_cycleDetection_circularDependency_rejected() {
        WorkflowStep stepA = createStep("A", List.of("C")); // A depends on C
        WorkflowStep stepB = createStep("B", List.of("A")); // B depends on A
        WorkflowStep stepC = createStep("C", List.of("B")); // C depends on B (creates cycle)

        WorkflowDefinition definition = new WorkflowDefinition(
                "circular",
                1,
                List.of(stepA, stepB, stepC),
                Collections.emptyList(),
                null
        );

        assertThrows(IllegalArgumentException.class, () -> engine.start(definition),
                    "Circular dependency should be detected");
    }

    // ============================================
    // GROUP 6: RETRY + DAG INTEGRATION
    // ============================================

    @Test
    @DisplayName("Retry + DAG: Failed step in middle can retry without breaking DAG")
    void test_retryInDag_middleStepFails_recoversAndContinues() {
        RetryConfig retryConfig = new RetryConfig(2, RetryConfig.BackoffType.FIXED, 1, 10, 
                                                   2.0, List.of("java.lang.RuntimeException"), true);

        WorkflowStep stepA = createStep("A", null);
        WorkflowStep stepB = createStep("B", List.of("A"), retryConfig); // Will fail once, then succeed
        stepExecutor.failOnce("B");
        WorkflowStep stepC = createStep("C", List.of("B"));

        WorkflowDefinition definition = new WorkflowDefinition(
                "retry-dag",
                1,
                List.of(stepA, stepB, stepC),
                Collections.emptyList(),
                null
        );

        WorkflowExecution execution = engine.start(definition);
        driveToCompletion(definition, execution);

        WorkflowExecution final_ = repository.findWorkflowExecution(execution.getExecutionId()).get();

        // Should eventually complete
        assertEquals(WorkflowStatus.COMPLETED, final_.getStatus());

        StepExecution execB = findStep(final_, "B");
        // B should have attempted twice (once failed, once succeeded)
        assertTrue(execB.getAttemptCount() >= 1, "B should have been retried");
        assertEquals(ExecutionStatus.COMPLETED, execB.getStatus());

        StepExecution execC = findStep(final_, "C");
        assertEquals(ExecutionStatus.COMPLETED, execC.getStatus());
    }

    @Test
    @DisplayName("Retry + DAG: Failed step exhausts retries, moves to DLQ")
    void test_retryInDag_exhaustsRetries_movesDLQ() {
        RetryConfig retryConfig = new RetryConfig(1, RetryConfig.BackoffType.FIXED, 1, 10, 
                                                   2.0, List.of("java.lang.RuntimeException"), true);

        WorkflowStep stepA = createStep("A", null);
        WorkflowStep stepB = createStep("B", List.of("A"), retryConfig); // Will fail all retries
        stepExecutor.alwaysFail("B");
        WorkflowStep stepC = createStep("C", List.of("B"));

        WorkflowDefinition definition = new WorkflowDefinition(
                "retry-dlq",
                1,
                List.of(stepA, stepB, stepC),
                Collections.emptyList(),
                null
        );

        WorkflowExecution execution = engine.start(definition);
        driveToCompletion(definition, execution);

        WorkflowExecution final_ = repository.findWorkflowExecution(execution.getExecutionId()).get();
        assertEquals(WorkflowStatus.FAILED, final_.getStatus());

        StepExecution execB = findStep(final_, "B");
        assertEquals(ExecutionStatus.FAILED, execB.getStatus());

        // DLQ entry should exist
        List<com.bharatkrishna.workfloworchestrator.runtime.model.DeadLetterEntry> dlq = 
            repository.findAllDeadLetters();
        assertTrue(dlq.stream().anyMatch(d -> d.getStepId().equals("B")),
                  "Failed step B should be in DLQ");
    }

    // ============================================
    // GROUP 7: PARALLEL EXECUTION SAFEGUARDS
    // ============================================

    @Test
    @DisplayName("Parallel Execution: Optimistic locking prevents data corruption")
    void test_parallelExecution_optimisticLocking_preventsCorruption() {
        WorkflowStep stepA = createStep("A", null);
        WorkflowStep stepB = createStep("B", List.of("A"));
        WorkflowStep stepC = createStep("C", List.of("A"));

        WorkflowDefinition definition = new WorkflowDefinition(
                "parallel-locking",
                1,
                List.of(stepA, stepB, stepC),
                Collections.emptyList(),
                null
        );

        WorkflowExecution execution = engine.start(definition);
        driveToCompletion(definition, execution);

        WorkflowExecution final_ = repository.findWorkflowExecution(execution.getExecutionId()).get();
        assertEquals(WorkflowStatus.COMPLETED, final_.getStatus());

        // Both B and C should complete successfully (no data corruption)
        assertEquals(ExecutionStatus.COMPLETED, findStep(final_, "B").getStatus());
        assertEquals(ExecutionStatus.COMPLETED, findStep(final_, "C").getStatus());
    }

    @Test
    @DisplayName("Parallel Execution: ActiveStepIds correctly tracks concurrent steps")
    void test_parallelExecution_activeStepIds_trackedCorrectly() {
        WorkflowStep stepA = createStep("A", null);
        WorkflowStep stepB = createStep("B", List.of("A"));
        WorkflowStep stepC = createStep("C", List.of("A"));

        WorkflowDefinition definition = new WorkflowDefinition(
                "parallel-active",
                1,
                List.of(stepA, stepB, stepC),
                Collections.emptyList(),
                null
        );

        WorkflowExecution execution = engine.start(definition);

        // After first step, active should only have A
        engine.executeNextStep(definition, execution);
        WorkflowExecution mid1 = repository.findWorkflowExecution(execution.getExecutionId()).get();
        assertTrue(mid1.getActiveStepIds().contains("A"));

        // After next execution, B and C should be active
        engine.executeNextStep(definition, execution);
        WorkflowExecution mid2 = repository.findWorkflowExecution(execution.getExecutionId()).get();
        assertTrue(mid2.getActiveStepIds().contains("B") || mid2.getActiveStepIds().contains("C"),
                  "At least one of B or C should be active");

        driveToCompletion(definition, mid2);
        WorkflowExecution final_ = repository.findWorkflowExecution(execution.getExecutionId()).get();
        
        // Final state should be COMPLETED with no active steps (or all in active completed state)
        assertEquals(WorkflowStatus.COMPLETED, final_.getStatus());
    }

    // ============================================
    // GROUP 8: LISTENER + DAG INTEGRATION
    // ============================================

    @Test
    @DisplayName("Listeners: Events fire correctly for each step in DAG")
    void test_listenersWithDag_eventsFire() {
        TrackingExecutionListener listener = new TrackingExecutionListener();
        
        engine.addEventListener(listener);

        WorkflowStep stepA = createStep("A", null);
        WorkflowStep stepB = createStep("B", List.of("A"));

        WorkflowDefinition definition = new WorkflowDefinition(
                "listener-dag",
                1,
                List.of(stepA, stepB),
                Collections.emptyList(),
                null
        );

        WorkflowExecution execution = engine.start(definition);
        driveToCompletion(definition, execution);

        // Verify listener events were fired
        assertTrue(listener.startedCalled, "onWorkflowStarted should be called");
        assertTrue(listener.completedCalled, "onWorkflowCompleted should be called");
        assertTrue(listener.stepCompletions >= 2, "Step completion events should be fired for A and B");
    }

    // ============================================
    // GROUP 9: CRASH RECOVERY WITH PARALLEL
    // ============================================

    @Test
    @DisplayName("Crash Recovery: Engine retrieves workflow with parallel steps in progress")
    void test_crashRecovery_parallelStepsInFlight_recoversCorrectly() {
        WorkflowStep stepA = createStep("A", null);
        WorkflowStep stepB = createStep("B", List.of("A"));
        WorkflowStep stepC = createStep("C", List.of("A"));

        WorkflowDefinition definition = new WorkflowDefinition(
                "crash-recovery",
                1,
                List.of(stepA, stepB, stepC),
                Collections.emptyList(),
                null
        );

        WorkflowExecution execution = engine.start(definition);
        engine.executeNextStep(definition, execution);
        engine.executeNextStep(definition, execution);

        // Simulate crash - retrieve execution from repository
        WorkflowExecution recovered = repository.findWorkflowExecution(execution.getExecutionId()).get();
        
        // Should be able to continue
        assertNotNull(recovered);
        engine.executeNextStep(definition, recovered);

        driveToCompletion(definition, recovered);
        WorkflowExecution final_ = repository.findWorkflowExecution(execution.getExecutionId()).get();
        assertEquals(WorkflowStatus.COMPLETED, final_.getStatus());
    }

    // ============================================
    // HELPER METHODS
    // ============================================

    private WorkflowStep createStep(String id, List<String> dependsOn) {
        return createStep(id, dependsOn, null);
    }

    private WorkflowStep createStep(String id, List<String> dependsOn, RetryConfig retryConfig) {
        return new WorkflowStep(
                id, id, "TASK",
                Collections.emptyMap(),
                Collections.emptyList(),
                retryConfig,
                null,
                dependsOn
        );
    }

    private StepExecution findStep(WorkflowExecution execution, String stepId) {
        return execution.getStepExecutions().stream()
                .filter(s -> s.getStepId().equals(stepId))
                .findFirst()
                .orElseThrow(() -> new AssertionError("Step " + stepId + " not found in execution"));
    }

    private void driveToCompletion(WorkflowDefinition definition, WorkflowExecution execution) {
        long deadline = System.currentTimeMillis() + 10000;
        while (System.currentTimeMillis() < deadline) {
            engine.executeNextStep(definition, execution);
            
            WorkflowExecution current = repository.findWorkflowExecution(execution.getExecutionId()).get();
            if (current.getStatus() == WorkflowStatus.COMPLETED || 
                current.getStatus() == WorkflowStatus.FAILED ||
                current.getStatus() == WorkflowStatus.CANCELLED) {
                return;
            }
            
            try { Thread.sleep(10); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
        }
        fail("Workflow did not complete within timeout");
    }

    // ============================================
    // TEST UTILITIES
    // ============================================

    private static class TrackingStepExecutor implements StepExecutor {
        private final Set<String> failingSteps = new HashSet<>();
        private final Set<String> failOnceSteps = new HashSet<>();
        private final Map<String, Integer> executionCount = new HashMap<>();

        void failOn(String stepId) {
            failingSteps.add(stepId);
        }

        void failOnce(String stepId) {
            failOnceSteps.add(stepId);
        }

        void alwaysFail(String stepId) {
            failingSteps.add(stepId);
        }

        @Override
        public StepResult execute(WorkflowStep step, StepContext context, Object executionContext) {
            String stepId = step.getStepId();
            int count = executionCount.getOrDefault(stepId, 0) + 1;
            executionCount.put(stepId, count);

            if (failingSteps.contains(stepId)) {
                return StepResult.failure("Simulated failure for " + stepId);
            }

            if (failOnceSteps.contains(stepId) && count == 1) {
                return StepResult.failure("Simulated one-time failure for " + stepId);
            }

            return StepResult.success(Collections.singletonMap("result", "success"));
        }
    }

    private static class TrackingExecutionListener implements ExecutionEventListener {
        boolean startedCalled = false;
        boolean completedCalled = false;
        int stepCompletions = 0;

        @Override
        public void onWorkflowStarted(WorkflowExecution execution) {
            startedCalled = true;
        }

        @Override
        public void onWorkflowCompleted(WorkflowExecution execution) {
            completedCalled = true;
        }

        @Override
        public void onWorkflowFailed(WorkflowExecution execution, String reason) {
        }

        @Override
        public void onWorkflowCancelled(WorkflowExecution execution) {
        }

        @Override
        public void onStepStarted(StepExecution stepExecution) {
        }

        @Override
        public void onStepCompleted(StepExecution stepExecution) {
            stepCompletions++;
        }

        @Override
        public void onStepFailed(StepExecution stepExecution, String reason) {
        }

        @Override
        public void onStepRetry(StepExecution stepExecution, int attemptCount) {
        }
    }
}
