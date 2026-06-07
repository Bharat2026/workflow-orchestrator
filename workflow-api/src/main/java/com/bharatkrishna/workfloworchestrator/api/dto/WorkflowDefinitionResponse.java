package com.bharatkrishna.workfloworchestrator.api.dto;

import java.time.Instant;
import java.util.List;
import java.util.Map;

public record WorkflowDefinitionResponse(
    String id,
    String name,
    int version,
    Instant createdAt,
    List<WorkflowDefinitionRequest.StepDefinition> steps
) {}
