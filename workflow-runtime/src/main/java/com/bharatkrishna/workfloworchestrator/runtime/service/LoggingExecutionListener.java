package com.bharatkrishna.workfloworchestrator.runtime.service;

import com.bharatkrishna.workfloworchestrator.runtime.service.ExecutionEventListener;
import com.bharatkrishna.workfloworchestrator.runtime.model.StepExecution;
import com.bharatkrishna.workfloworchestrator.runtime.model.WorkflowExecution;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;

/**
 * Standard logger for workflow execution events.
 */
public class LoggingExecutionListener implements ExecutionEventListener {

    private static final Logger logger = LoggerFactory.getLogger(LoggingExecutionListener.class);

    @Override
    public void onWorkflowStarted(WorkflowExecution execution) {
        try {
            MDC.put("executionId", execution.getExecutionId());
            MDC.put("workflowId", execution.getWorkflowId());
            logger.info("Workflow STARTED");
        } finally {
            MDC.clear();
        }
    }

    @Override
    public void onWorkflowCompleted(WorkflowExecution execution) {
        try {
            MDC.put("executionId", execution.getExecutionId());
            logger.info("Workflow COMPLETED");
        } finally {
            MDC.clear();
        }
    }

    @Override
    public void onWorkflowFailed(WorkflowExecution execution, String reason) {
        try {
            MDC.put("executionId", execution.getExecutionId());
            MDC.put("failureReason", reason);
            logger.error("Workflow FAILED: Reason={}", reason);
        } finally {
            MDC.clear();
        }
    }

    @Override
    public void onWorkflowCancelled(WorkflowExecution execution) {
        try {
            MDC.put("executionId", execution.getExecutionId());
            logger.info("Workflow CANCELLED");
        } finally {
            MDC.clear();
        }
    }

    @Override
    public void onStepStarted(StepExecution stepExecution) {
        try {
            MDC.put("executionId", stepExecution.getExecutionId());
            MDC.put("stepId", stepExecution.getStepId());
            MDC.put("attempt", String.valueOf(stepExecution.getAttemptCount()));
            logger.info("Step STARTED");
        } finally {
            MDC.clear();
        }
    }

    @Override
    public void onStepCompleted(StepExecution stepExecution) {
        try {
            MDC.put("executionId", stepExecution.getExecutionId());
            MDC.put("stepId", stepExecution.getStepId());
            logger.info("Step COMPLETED");
        } finally {
            MDC.clear();
        }
    }

    @Override
    public void onStepFailed(StepExecution stepExecution, String reason) {
        try {
            MDC.put("executionId", stepExecution.getExecutionId());
            MDC.put("stepId", stepExecution.getStepId());
            MDC.put("failureReason", reason);
            logger.warn("Step FAILED: Reason={}", reason);
        } finally {
            MDC.clear();
        }
    }

    @Override
    public void onStepRetry(StepExecution stepExecution, int attemptCount) {
        try {
            MDC.put("executionId", stepExecution.getExecutionId());
            MDC.put("stepId", stepExecution.getStepId());
            MDC.put("attempt", String.valueOf(attemptCount));
            MDC.put("nextRetry", String.valueOf(stepExecution.getRetryAt()));
            logger.info("Step RETRY");
        } finally {
            MDC.clear();
        }
    }
}
