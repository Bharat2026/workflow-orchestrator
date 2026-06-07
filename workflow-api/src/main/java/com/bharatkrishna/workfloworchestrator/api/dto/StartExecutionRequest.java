package com.bharatkrishna.workfloworchestrator.api.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * Request body for starting a workflow execution.
 */
public record StartExecutionRequest(
    @JsonProperty("idempotencyKey") String idempotencyKey
) {}
