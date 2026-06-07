package com.bharatkrishna.workfloworchestrator.runtime.service;

import com.bharatkrishna.workfloworchestrator.runtime.model.ExecutionAuditLog;
import com.bharatkrishna.workfloworchestrator.runtime.model.StepExecution;
import com.bharatkrishna.workfloworchestrator.runtime.model.WorkflowExecution;
import com.bharatkrishna.workfloworchestrator.runtime.repository.ExecutionRepository;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Instant;

/**
 * Execution listener that records audit logs for workflow and step execution events.
 */
public class AuditExecutionListener implements ExecutionEventListener {

    private static final Logger logger = LoggerFactory.getLogger(AuditExecutionListener.class);
    private final ExecutionRepository repository;

    public AuditExecutionListener(ExecutionRepository repository) {
        this.repository = repository;
    }

    @Override
    public void onWorkflowStarted(WorkflowExecution execution) {
        saveLog(execution.getExecutionId(), null, "WORKFLOW_STARTED", "Workflow started");
    }

    @Override
    public void onWorkflowCompleted(WorkflowExecution execution) {
        saveLog(execution.getExecutionId(), null, "WORKFLOW_COMPLETED", "Workflow completed");
    }

    @Override
    public void onWorkflowFailed(WorkflowExecution execution, String reason) {
        saveLog(execution.getExecutionId(), null, "WORKFLOW_FAILED", "Reason: " + reason);
    }

    @Override
    public void onWorkflowCancelled(WorkflowExecution execution) {
        saveLog(execution.getExecutionId(), null, "WORKFLOW_CANCELLED", "Workflow cancelled");
    }

    @Override
    public void onStepStarted(StepExecution stepExecution) {
        saveLog(stepExecution.getExecutionId(), stepExecution.getStepId(), "STEP_STARTED", 
                "Attempt: " + stepExecution.getAttemptCount());
    }

    @Override
    public void onStepCompleted(StepExecution stepExecution) {
        saveLog(stepExecution.getExecutionId(), stepExecution.getStepId(), "STEP_COMPLETED", "Step completed successfully");
    }

    @Override
    public void onStepFailed(StepExecution stepExecution, String reason) {
        saveLog(stepExecution.getExecutionId(), stepExecution.getStepId(), "STEP_FAILED", "Reason: " + reason);
    }

    @Override
    public void onStepRetry(StepExecution stepExecution, int attemptCount) {
        saveLog(stepExecution.getExecutionId(), stepExecution.getStepId(), "STEP_RETRY", 
                "Retry attempt: " + attemptCount + ", Next retry at: " + stepExecution.getRetryAt());
    }

    private void saveLog(String executionId, String stepId, String eventType, String eventData) {
        try {
            repository.saveAuditLog(new ExecutionAuditLog(executionId, stepId, eventType, eventData));
        } catch (Exception e) {
            // Audit logging failure should not fail the workflow execution, but we should log it.
            logger.error("Failed to save audit log: executionId={}, stepId={}, eventType={}", executionId, stepId, eventType, e);
        }
    }
}
