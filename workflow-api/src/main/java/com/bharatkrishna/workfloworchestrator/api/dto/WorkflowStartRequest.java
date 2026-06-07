package com.bharatkrishna.workfloworchestrator.api.dto;

public record WorkflowStartRequest(
    String workflowName,
    Object inputData
) {}
