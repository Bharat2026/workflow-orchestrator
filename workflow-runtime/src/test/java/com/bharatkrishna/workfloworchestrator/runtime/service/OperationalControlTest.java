package com.bharatkrishna.workfloworchestrator.runtime.service;

import com.bharatkrishna.workfloworchestrator.core.context.StepContext;
import com.bharatkrishna.workfloworchestrator.core.context.StepResult;
import com.bharatkrishna.workfloworchestrator.core.engine.retry.RetryPolicy;
import com.bharatkrishna.workfloworchestrator.core.engine.transition.TransitionResolver;
import com.bharatkrishna.workfloworchestrator.core.engine.validation.WorkflowValidator;
import com.bharatkrishna.workfloworchestrator.core.executor.StepExecutor;
import com.bharatkrishna.workfloworchestrator.core.model.StepTransition;
import com.bharatkrishna.workfloworchestrator.core.model.WorkflowDefinition;
import com.bharatkrishna.workfloworchestrator.core.model.WorkflowStep;
import com.bharatkrishna.workfloworchestrator.core.model.enums.ExecutionStatus;
import com.bharatkrishna.workfloworchestrator.core.model.enums.StepType;
import com.bharatkrishna.workfloworchestrator.core.model.enums.WorkflowStatus;
import com.bharatkrishna.workfloworchestrator.runtime.model.WorkflowExecution;
import com.bharatkrishna.workfloworchestrator.runtime.repository.ExecutionRepository;
import com.bharatkrishna.workfloworchestrator.runtime.repository.impl.InMemoryExecutionRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.time.Duration;
import java.util.Collections;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

class OperationalControlTest {

    private DurableWorkflowEngine engine;
    private ExecutionRepository repository;
    private WorkflowDefinition definition;
    private StepExecutor stepExecutor;

    @BeforeEach
    void setUp() {
        repository = new InMemoryExecutionRepository();
        stepExecutor = Mockito.mock(StepExecutor.class);
        TransitionResolver transitionResolver = Mockito.mock(TransitionResolver.class);
        WorkflowValidator validator = Mockito.mock(WorkflowValidator.class);
        RetryPolicy retryPolicy = Mockito.mock(RetryPolicy.class);

        engine = new DurableWorkflowEngine(
                repository,
                stepExecutor,
                transitionResolver,
                new java.util.ArrayList<>()
        );

        WorkflowStep step1 = new WorkflowStep("step1", "Step 1", StepType.TASK);
        definition = new WorkflowDefinition("test-wf", Collections.singletonList(step1), Collections.emptyList(), "step1");
    }

    @Test
    void testPauseAndResume() {
        // Mock step execution to be RUNNING (incomplete) so workflow stays RUNNING
        when(stepExecutor.execute(any(WorkflowStep.class), any(StepContext.class)))
                .thenReturn(new StepResult(ExecutionStatus.RUNNING, Collections.emptyMap(), null, java.time.Instant.now(), java.time.Instant.now()));

        // 1. Start Workflow
        WorkflowExecution execution = engine.start(definition);
        assertEquals(WorkflowStatus.CREATED, execution.getStatus());

        // Simulate poller picking it up (transition to RUNNING)
        engine.executeNextStep(definition, execution);
        
        // Refresh execution
        execution = repository.findWorkflowExecution(execution.getExecutionId()).get();
        assertEquals(WorkflowStatus.RUNNING, execution.getStatus());

        // 2. Pause Workflow
        engine.pauseExecution(execution.getExecutionId());
        
        // Verify status
        WorkflowExecution paused = repository.findWorkflowExecution(execution.getExecutionId()).get();
        assertEquals(WorkflowStatus.PAUSED, paused.getStatus());

        // 3. Verify Poller would not pick it up
        Optional<WorkflowExecution> polled = repository.pollAndLockNextExecution("worker-1", Duration.ofSeconds(10));
        assertFalse(polled.isPresent(), "Poller should not pick up PAUSED execution");

        // 4. Resume Workflow
        engine.resumeExecution(execution.getExecutionId());

        // Verify status
        WorkflowExecution resumed = repository.findWorkflowExecution(execution.getExecutionId()).get();
        assertEquals(WorkflowStatus.RUNNING, resumed.getStatus());

        // 5. Verify Poller picks it up
        polled = repository.pollAndLockNextExecution("worker-1", Duration.ofSeconds(10));
        assertTrue(polled.isPresent(), "Poller should pick up RUNNING execution");
        assertEquals(execution.getExecutionId(), polled.get().getExecutionId());
    }

    @Test
    void testPauseTerminalExecution() {
        WorkflowExecution execution = engine.start(definition);
        execution.setStatus(WorkflowStatus.COMPLETED);
        repository.saveWorkflowExecution(execution);

        assertThrows(IllegalStateException.class, () -> engine.pauseExecution(execution.getExecutionId()));
    }

    @Test
    void testResumeNonPausedExecution() {
        WorkflowExecution execution = engine.start(definition);
        execution.setStatus(WorkflowStatus.RUNNING);
        repository.saveWorkflowExecution(execution);

        assertThrows(IllegalStateException.class, () -> engine.resumeExecution(execution.getExecutionId()));
    }
}
