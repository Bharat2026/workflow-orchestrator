package com.bharatkrishna.workfloworchestrator.core.executor;

import com.bharatkrishna.workfloworchestrator.core.model.WorkflowStep;
import com.bharatkrishna.workfloworchestrator.core.context.StepContext;
import com.bharatkrishna.workfloworchestrator.core.context.StepResult;

/**
 * Executes ONE step.
 * Contains step-specific business logic.
 * 
 * V3.4 Enhancement: Now receives ExecutionContext for workflow-level data flow.
 */
public interface StepExecutor {

    /**
     * Execute the given workflow step with access to workflow-level context.
     *
     * @param step workflow step to execute
     * @param context current step context (per-step)
     * @param executionContext workflow-level context containing state and step results
     * @return result of the step execution
     */
    StepResult execute(WorkflowStep step, StepContext context, Object executionContext);

    /**
     * Legacy method for backward compatibility.
     * Implementations should default ExecutionContext to null.
     *
     * @param step workflow step to execute
     * @param context current step context
     * @return result of the step execution
     */
    default StepResult execute(WorkflowStep step, StepContext context) {
        return execute(step, context, null);
    }
}
