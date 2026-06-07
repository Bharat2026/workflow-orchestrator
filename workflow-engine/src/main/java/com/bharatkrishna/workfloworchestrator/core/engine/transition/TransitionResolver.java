package com.bharatkrishna.workfloworchestrator.core.engine.transition;

import com.bharatkrishna.workfloworchestrator.core.model.WorkflowDefinition;
import com.bharatkrishna.workfloworchestrator.core.model.WorkflowStep;
import com.bharatkrishna.workfloworchestrator.core.context.ExecutionContext;

/**
 * Determines the next step to move to.
 * Encapsulates transition logic.
 */
public interface TransitionResolver {

    /**
     * Resolve the next step ID from the current step.
     *
     * @param currentStep current workflow step
     * @param context workflow execution context
     * @return next step ID, or null if workflow is complete
     */
    String resolveNextStepId(WorkflowStep currentStep, ExecutionContext context, WorkflowDefinition definition);
}
