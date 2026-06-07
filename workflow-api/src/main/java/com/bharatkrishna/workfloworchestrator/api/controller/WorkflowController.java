package com.bharatkrishna.workfloworchestrator.api.controller;

import com.bharatkrishna.workfloworchestrator.api.dto.WorkflowDefinitionRequest;
import com.bharatkrishna.workfloworchestrator.api.dto.WorkflowDefinitionResponse;
import com.bharatkrishna.workfloworchestrator.api.service.WorkflowEngineAdapter;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/workflows")
public class WorkflowController {

    private final WorkflowEngineAdapter service;

    public WorkflowController(WorkflowEngineAdapter service) {
        this.service = service;
    }

    /**
     * Create/Register a new Workflow Definition.
     * POST /workflows
     */
    @PostMapping
    public ResponseEntity<WorkflowDefinitionResponse> createWorkflow(@RequestBody WorkflowDefinitionRequest request) {
        return service.registerWorkflow(request)
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.badRequest().build());
    }

    /**
     * Deprecate a specific version of a workflow.
     * POST /workflows/{name}/versions/{version}/deprecate
     */
    @PostMapping("/{name}/versions/{version}/deprecate")
    public ResponseEntity<Void> deprecateWorkflow(@PathVariable String name, @PathVariable int version) {
        service.deprecateWorkflow(name, version);
        return ResponseEntity.ok().build();
    }
}
