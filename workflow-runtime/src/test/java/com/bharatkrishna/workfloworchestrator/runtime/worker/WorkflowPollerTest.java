package com.bharatkrishna.workfloworchestrator.runtime.worker;

import com.bharatkrishna.workfloworchestrator.core.model.WorkflowDefinition;
import com.bharatkrishna.workfloworchestrator.core.model.enums.WorkflowStatus;
import com.bharatkrishna.workfloworchestrator.runtime.model.WorkflowExecution;
import com.bharatkrishna.workfloworchestrator.runtime.repository.ExecutionRepository;
import com.bharatkrishna.workfloworchestrator.core.repository.WorkflowDefinitionRepository;
import com.bharatkrishna.workfloworchestrator.runtime.service.WorkflowEngine;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;

import java.time.Duration;
import java.util.Optional;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

class WorkflowPollerTest {

    @Mock
    private ExecutionRepository executionRepository;

    @Mock
    private WorkflowDefinitionRepository definitionRepository;

    @Mock
    private WorkflowEngine workflowEngine;

    private WorkflowPoller poller;

    @BeforeEach
    void setUp() {
        MockitoAnnotations.openMocks(this);
        poller = new WorkflowPoller(executionRepository, definitionRepository, workflowEngine);
    }

    @AfterEach
    void tearDown() {
        poller.stop();
    }

    @Test
    void testPollAndProcessSuccess() throws InterruptedException {
        // Arrange
        WorkflowExecution execution = new WorkflowExecution("exec-1", "wf-1", 1, WorkflowStatus.IN_PROGRESS, "start", java.time.Instant.now(), null, 0, null, null);
        
        WorkflowDefinition definition = new WorkflowDefinition("wf-1", null, null, "start");

        when(executionRepository.pollAndLockNextExecution(anyString(), any(Duration.class)))
                .thenReturn(Optional.of(execution))
                .thenReturn(Optional.empty()); // Only find one

        when(definitionRepository.findByNameAndVersion("wf-1", 1))
                .thenReturn(Optional.of(definition));

        // Mock engine execution to complete the workflow
        doAnswer(invocation -> {
            WorkflowExecution exec = invocation.getArgument(1);
            exec.setStatus(WorkflowStatus.COMPLETED);
            return null;
        }).when(workflowEngine).executeNextStep(any(WorkflowDefinition.class), any(WorkflowExecution.class));

        // Mock finding the execution again after processing (to check status)
        when(executionRepository.findWorkflowExecution("exec-1"))
                .thenReturn(Optional.of(execution));

        // Act
        poller.start();

        // Allow some time for the poller to pick up and process
        Thread.sleep(1000);

        // Assert
        verify(executionRepository, atLeastOnce()).pollAndLockNextExecution(anyString(), any(Duration.class));
        verify(definitionRepository).findByNameAndVersion("wf-1", 1);
        verify(workflowEngine).executeNextStep(any(WorkflowDefinition.class), eq(execution));
    }

    @Test
    void testDefinitionNotFound() throws InterruptedException {
        // Arrange
        WorkflowExecution execution = new WorkflowExecution("exec-1", "wf-1", 1, WorkflowStatus.IN_PROGRESS, "start", java.time.Instant.now(), null, 0, null, null);

        when(executionRepository.pollAndLockNextExecution(anyString(), any(Duration.class)))
                .thenReturn(Optional.of(execution))
                .thenReturn(Optional.empty());

        when(definitionRepository.findByNameAndVersion("wf-1", 1))
                .thenReturn(Optional.empty());

        // Act
        poller.start();
        Thread.sleep(1000);

        // Assert
        verify(executionRepository).saveWorkflowExecution(argThat(exec -> 
            exec.getStatus() == WorkflowStatus.FAILED && 
            exec.getFailureReason().contains("Definition not found")
        ));
    }

    @Test
    void testLongRunningStepRenewal() throws InterruptedException {
        // Arrange
        WorkflowExecution execution = new WorkflowExecution("exec-1", "wf-1", 1, WorkflowStatus.IN_PROGRESS, "start", java.time.Instant.now(), null, 0, null, null);
        WorkflowDefinition definition = new WorkflowDefinition("wf-1", null, null, "start");

        when(executionRepository.pollAndLockNextExecution(anyString(), any(Duration.class)))
                .thenReturn(Optional.of(execution))
                .thenReturn(Optional.empty());

        when(definitionRepository.findByNameAndVersion("wf-1", 1))
                .thenReturn(Optional.of(definition));

        // Mock engine to keep it IN_PROGRESS (simulate long step)
        CountDownLatch latch = new CountDownLatch(1);
        doAnswer(invocation -> {
            // Simulate work
            latch.countDown();
            // Don't change status, remains IN_PROGRESS
            return null;
        }).when(workflowEngine).executeNextStep(any(WorkflowDefinition.class), any(WorkflowExecution.class));

        // Return execution as IN_PROGRESS
        when(executionRepository.findWorkflowExecution("exec-1"))
                .thenReturn(Optional.of(execution));

        // Act
        poller.start();
        
        // Wait for first execution
        latch.await(2, TimeUnit.SECONDS);
        
        // Stop the poller to prevent infinite loop in test, but we want to verify renewal happened
        // The loop in processExecution checks running.get()
        poller.stop();

        // Assert
        // Since we stopped, the loop should exit.
        // We verify that we checked for updates
        verify(executionRepository, atLeastOnce()).findWorkflowExecution("exec-1");
        
        // And we should have extended the lock
        verify(executionRepository, atLeastOnce()).extendLock(eq("exec-1"), anyString(), any(Duration.class));
    }
}
