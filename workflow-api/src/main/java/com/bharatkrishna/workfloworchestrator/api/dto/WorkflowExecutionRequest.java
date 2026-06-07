package com.bharatkrishna.workfloworchestrator.api.dto;

import java.util.Map;

public record WorkflowExecutionRequest(
    Map<String, Object> input
) {}
