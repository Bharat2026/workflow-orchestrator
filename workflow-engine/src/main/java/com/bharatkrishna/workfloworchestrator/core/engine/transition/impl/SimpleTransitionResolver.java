package com.bharatkrishna.workfloworchestrator.core.engine.transition.impl;

import com.bharatkrishna.workfloworchestrator.core.engine.transition.TransitionResolver;
import com.bharatkrishna.workfloworchestrator.core.model.StepTransition;
import com.bharatkrishna.workfloworchestrator.core.model.TransitionCondition;
import com.bharatkrishna.workfloworchestrator.core.model.WorkflowDefinition;
import com.bharatkrishna.workfloworchestrator.core.context.ExecutionContext;
import com.bharatkrishna.workfloworchestrator.core.model.WorkflowStep;

/**
 * Resolves transitions in a linear, happy-path manner.
 */
public class SimpleTransitionResolver implements TransitionResolver {

    @Override
    public String resolveNextStepId(WorkflowStep currentStep,
                                    ExecutionContext context,
                                    WorkflowDefinition definition) {

        // Resolve using workflow-level transitions (definition)
        if (definition.getTransitions() == null || definition.getTransitions().isEmpty()) {
            return null;
        }

        // Find a transition whose fromStepId matches current step and whose condition is satisfied
        for (StepTransition t : definition.getTransitions()) {
            if (!t.getFromStepId().equals(currentStep.getStepId())) {
                continue;
            }

            // v0: only ALWAYS transitions are taken; others are skipped
            if (t.getCondition() == TransitionCondition.ALWAYS) {
                return t.getToStepId();
            }
        }

        return null;
    }
}
