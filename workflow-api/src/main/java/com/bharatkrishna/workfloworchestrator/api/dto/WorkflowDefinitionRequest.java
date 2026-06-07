package com.bharatkrishna.workfloworchestrator.api.dto;

import java.util.List;
import java.util.Map;

public record WorkflowDefinitionRequest(
    String name,
    List<StepDefinition> steps,
    List<TransitionDefinition> transitions
) {
    public record StepDefinition(
        String id,
        String name,
        String type,
        Map<String, Object> config
    ) {}

    public record TransitionDefinition(
        String fromStepId,
        String toStepId,
        String condition
    ) {}
}
