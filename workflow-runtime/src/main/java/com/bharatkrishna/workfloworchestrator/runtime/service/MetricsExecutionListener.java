package com.bharatkrishna.workfloworchestrator.runtime.service;

import com.bharatkrishna.workfloworchestrator.runtime.model.StepExecution;
import com.bharatkrishna.workfloworchestrator.runtime.model.WorkflowExecution;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Tags;

import java.time.Duration;
import java.time.Instant;

/**
 * Execution listener that records metrics using Micrometer.
 */
public class MetricsExecutionListener implements ExecutionEventListener {

    private final MeterRegistry meterRegistry;

    public MetricsExecutionListener(MeterRegistry meterRegistry) {
        this.meterRegistry = meterRegistry;
    }

    @Override
    public void onWorkflowStarted(WorkflowExecution execution) {
        meterRegistry.counter("workflow.started", "workflowId", execution.getWorkflowId()).increment();
    }

    @Override
    public void onWorkflowCompleted(WorkflowExecution execution) {
        meterRegistry.counter("workflow.completed", "workflowId", execution.getWorkflowId()).increment();
        recordWorkflowDuration(execution, "success");
    }

    @Override
    public void onWorkflowFailed(WorkflowExecution execution, String reason) {
        meterRegistry.counter("workflow.failed", "workflowId", execution.getWorkflowId(), "reason", reason).increment();
        recordWorkflowDuration(execution, "failed");
    }

    @Override
    public void onWorkflowCancelled(WorkflowExecution execution) {
        meterRegistry.counter("workflow.cancelled", "workflowId", execution.getWorkflowId()).increment();
        recordWorkflowDuration(execution, "cancelled");
    }

    @Override
    public void onStepStarted(StepExecution stepExecution) {
        meterRegistry.counter("step.started", "stepId", stepExecution.getStepId()).increment();
    }

    @Override
    public void onStepCompleted(StepExecution stepExecution) {
        meterRegistry.counter("step.completed", "stepId", stepExecution.getStepId()).increment();
        recordStepDuration(stepExecution, "success");
    }

    @Override
    public void onStepFailed(StepExecution stepExecution, String reason) {
        meterRegistry.counter("step.failed", "stepId", stepExecution.getStepId(), "reason", reason).increment();
        recordStepDuration(stepExecution, "failed");
    }

    @Override
    public void onStepRetry(StepExecution stepExecution, int attemptCount) {
        meterRegistry.counter("step.retry", "stepId", stepExecution.getStepId()).increment();
    }

    private void recordWorkflowDuration(WorkflowExecution execution, String status) {
        if (execution.getStartedAt() != null && execution.getCompletedAt() != null) {
            Duration duration = Duration.between(execution.getStartedAt(), execution.getCompletedAt());
            meterRegistry.timer("workflow.duration", 
                    Tags.of("workflowId", execution.getWorkflowId(), "status", status))
                    .record(duration);
        }
    }

    private void recordStepDuration(StepExecution stepExecution, String status) {
        if (stepExecution.getStartedAt() != null && stepExecution.getCompletedAt() != null) {
            Duration duration = Duration.between(stepExecution.getStartedAt(), stepExecution.getCompletedAt());
            meterRegistry.timer("step.duration",
                    Tags.of("stepId", stepExecution.getStepId(), "status", status))
                    .record(duration);
        }
    }
}
