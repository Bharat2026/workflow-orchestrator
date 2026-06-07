package com.bharatkrishna.workfloworchestrator.runtime.model;

import com.bharatkrishna.workfloworchestrator.core.model.enums.WorkflowStatus;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

public class WorkflowExecutionTest {

    @Test
    public void testValidTransitions() {
        WorkflowExecution execution = new WorkflowExecution("wf-1", 1, "step-1");
        assertEquals(WorkflowStatus.CREATED, execution.getStatus());

        // CREATED -> RUNNING
        execution.setStatus(WorkflowStatus.RUNNING);
        assertEquals(WorkflowStatus.RUNNING, execution.getStatus());

        // RUNNING -> PAUSED
        execution.setStatus(WorkflowStatus.PAUSED);
        assertEquals(WorkflowStatus.PAUSED, execution.getStatus());

        // PAUSED -> RUNNING
        execution.setStatus(WorkflowStatus.RUNNING);
        assertEquals(WorkflowStatus.RUNNING, execution.getStatus());

        // RUNNING -> COMPLETED
        execution.setStatus(WorkflowStatus.COMPLETED);
        assertEquals(WorkflowStatus.COMPLETED, execution.getStatus());
    }

    @Test
    public void testInvalidTransitions() {
        WorkflowExecution execution = new WorkflowExecution("wf-1", 1, "step-1");

        // CREATED -> COMPLETED (Now Valid for empty workflows or manual intervention)
        execution.setStatus(WorkflowStatus.COMPLETED);
        
        // Reset to CREATED for other tests? No, can't go back.
        // Let's create new execution for other tests.
        execution = new WorkflowExecution("wf-1", 1, "step-1");

        // CREATED -> RUNNING (Valid)
        execution.setStatus(WorkflowStatus.RUNNING);

        // RUNNING -> CREATED (Invalid)
        final WorkflowExecution finalExecution = execution;
        assertThrows(IllegalStateException.class, () -> {
            finalExecution.setStatus(WorkflowStatus.CREATED);
        });

        // RUNNING -> COMPLETED (Valid)
        execution.setStatus(WorkflowStatus.COMPLETED);

        // COMPLETED -> RUNNING (Invalid)
        assertThrows(IllegalStateException.class, () -> {
            finalExecution.setStatus(WorkflowStatus.RUNNING);
        });
    }
}
