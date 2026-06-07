package com.bharatkrishna.workfloworchestrator.runtime.service;

import com.bharatkrishna.workfloworchestrator.runtime.model.StepExecution;
import com.bharatkrishna.workfloworchestrator.runtime.model.WorkflowExecution;

/**
 * Interface for listening to workflow and step execution events.
 * Enables observability and monitoring.
 */
public interface ExecutionEventListener {
    
    void onWorkflowStarted(WorkflowExecution execution);
    
    void onWorkflowCompleted(WorkflowExecution execution);
    
    void onWorkflowFailed(WorkflowExecution execution, String reason);

    void onWorkflowCancelled(WorkflowExecution execution);
    
    void onStepStarted(StepExecution stepExecution);
    
    void onStepCompleted(StepExecution stepExecution);
    
    void onStepFailed(StepExecution stepExecution, String reason);
    
    void onStepRetry(StepExecution stepExecution, int attemptCount);
}
