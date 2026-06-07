package com.bharatkrishna.workfloworchestrator.core.engine.validation;

import com.bharatkrishna.workfloworchestrator.core.engine.exception.WorkflowValidationException;
import com.bharatkrishna.workfloworchestrator.core.model.WorkflowDefinition;
import com.bharatkrishna.workfloworchestrator.core.model.WorkflowStep;

import java.util.HashSet;
import java.util.Set;

public class WorkflowValidator {

    public void validate(WorkflowDefinition definition) {

        if (definition == null) {
            throw new WorkflowValidationException("WorkflowDefinition cannot be null");
        }

        if (definition.getSteps() == null || definition.getSteps().isEmpty()) {
            throw new WorkflowValidationException("Workflow must contain at least one step");
        }

        // Collect all stepIds
        Set<String> stepIds = new HashSet<>();
        for (WorkflowStep step : definition.getSteps()) {
            if (step.getStepId() == null) {
                throw new WorkflowValidationException("Step ID cannot be null");
            }
            stepIds.add(step.getStepId());
        }

        // Validate start step exists
        if (definition.getStartStepId() == null || !stepIds.contains(definition.getStartStepId())) {
            throw new WorkflowValidationException("Invalid or missing startStepId: " + definition.getStartStepId());
        }

        // Validate transitions
        definition.getTransitions().forEach(transition -> {
            if (!stepIds.contains(transition.getToStepId())) {
                throw new WorkflowValidationException(
                        "Invalid transition target step: " + transition.getToStepId()
                );
            }
        });
    }
}
