package com.bharatkrishna.workfloworchestrator.api.dto;

import com.bharatkrishna.workfloworchestrator.core.model.enums.ExecutionStatus;
import java.time.Instant;
import java.util.Map;

public record StepExecutionResponse(
    String stepId,
    String executionId,
    ExecutionStatus status,
    int attemptCount,
    String lastError,
    Instant startedAt,
    Instant completedAt,
    Map<String, Object> output
) {}
