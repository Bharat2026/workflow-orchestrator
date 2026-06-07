package com.bharatkrishna.workfloworchestrator.api.controller;

import com.bharatkrishna.workfloworchestrator.api.dto.WorkflowExecutionResponse;
import com.bharatkrishna.workfloworchestrator.api.dto.StartExecutionRequest;
import com.bharatkrishna.workfloworchestrator.api.dto.StepExecutionResponse;
import com.bharatkrishna.workfloworchestrator.api.service.WorkflowEngineAdapter;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
public class ExecutionController {

    private final WorkflowEngineAdapter service;

    public ExecutionController(WorkflowEngineAdapter service) {
        this.service = service;
    }

    @GetMapping("/api/ping")
    public String ping() {
        return "pong";
    }

    /**
     * Trigger a new execution for a specific workflow.
     * POST /workflows/{id}/executions
     */
    @PostMapping("/api/workflows/{workflowId}/executions")
    public ResponseEntity<WorkflowExecutionResponse> startExecution(
            @PathVariable("workflowId") String workflowId,
            @RequestBody(required = false) StartExecutionRequest request) {
        String idempotencyKey = (request != null) ? request.idempotencyKey() : null;
        return service.startWorkflow(workflowId, idempotencyKey)
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.notFound().build());
    }

    /**
     * Cancel a running execution.
     * POST /api/executions/{executionId}/cancel
     */
    @PostMapping("/api/executions/{executionId}/cancel")
    public ResponseEntity<Void> cancelExecution(@PathVariable("executionId") String executionId) {
        try {
            boolean cancelled = service.cancelWorkflow(executionId);
            if (!cancelled) {
                return ResponseEntity.notFound().build();
            }
            return ResponseEntity.accepted().build();
        } catch (IllegalStateException e) {
            // 409 Conflict if workflow is already completed/failed
            return ResponseEntity.status(409).build();
        }
    }

    /**
     * Pause a running execution.
     * POST /api/executions/{executionId}/pause
     */
    @PostMapping("/api/executions/{executionId}/pause")
    public ResponseEntity<Void> pauseExecution(@PathVariable("executionId") String executionId) {
        try {
            boolean paused = service.pauseWorkflow(executionId);
            if (!paused) {
                return ResponseEntity.notFound().build();
            }
            return ResponseEntity.accepted().build();
        } catch (IllegalStateException e) {
            // 409 Conflict if workflow is already terminal
            return ResponseEntity.status(409).build();
        }
    }

    /**
     * Resume a paused execution.
     * POST /api/executions/{executionId}/resume
     */
    @PostMapping("/api/executions/{executionId}/resume")
    public ResponseEntity<Void> resumeExecution(@PathVariable("executionId") String executionId) {
        try {
            boolean resumed = service.resumeWorkflow(executionId);
            if (!resumed) {
                return ResponseEntity.notFound().build();
            }
            return ResponseEntity.accepted().build();
        } catch (IllegalStateException e) {
            // 409 Conflict if workflow is not PAUSED
            return ResponseEntity.status(409).build();
        }
    }

    /**
     * Get details of a specific execution.
     * GET /executions/{executionId}
     */
    @GetMapping("/api/executions/{executionId}")
    public ResponseEntity<WorkflowExecutionResponse> getExecution(@PathVariable("executionId") String executionId) {
        return service.getExecution(executionId)
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.notFound().build());
    }

    /**
     * Get step details for a specific execution.
     * GET /executions/{executionId}/steps
     */
    @GetMapping("/api/executions/{executionId}/steps")
    public ResponseEntity<List<StepExecutionResponse>> getExecutionSteps(@PathVariable("executionId") String executionId) {
        return service.getExecution(executionId)
                .map(WorkflowExecutionResponse::steps)
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.notFound().build());
    }
}
