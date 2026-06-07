package com.bharatkrishna.workfloworchestrator.api.controller;

import com.bharatkrishna.workfloworchestrator.properties.WorkflowProperties;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Controller to expose the current configuration of the worker.
 * This provides observability into the system's operational parameters.
 */
@RestController
@RequestMapping("/api/config")
public class ConfigurationController {

    private final WorkflowProperties workflowProperties;

    public ConfigurationController(WorkflowProperties workflowProperties) {
        this.workflowProperties = workflowProperties;
    }

    @GetMapping
    public ResponseEntity<WorkflowProperties> getConfiguration() {
        return ResponseEntity.ok(workflowProperties);
    }
}
