package com.bharatkrishna.workfloworchestrator.api.dto;

import com.bharatkrishna.workfloworchestrator.core.model.enums.WorkflowStatus;
import java.time.Instant;
import java.util.List;

public record WorkflowExecutionResponse(
    String executionId,
    String workflowId,
    String idempotencyKey,
    WorkflowStatus status,
    String currentStepId,
    Instant startedAt,
    Instant completedAt,
    List<StepExecutionResponse> steps
) {}
