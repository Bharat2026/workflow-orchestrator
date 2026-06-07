package com.bharatkrishna.workfloworchestrator.core.model;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Workflow definition (blueprint, not execution).
 */
public class Workflow {

    private final String workflowId;
    private String name;
    private List<WorkflowStep> steps;
    private Instant createdAt;
    private Instant updatedAt;

    public Workflow(String name) {
        this.workflowId = UUID.randomUUID().toString();
        this.name = name;
        this.createdAt = Instant.now();
        this.updatedAt = Instant.now();
    }

    public String getWorkflowId() {
        return workflowId;
    }

    public String getName() {
        return name;
    }

    public List<WorkflowStep> getSteps() {
        return steps;
    }

    public void setSteps(List<WorkflowStep> steps) {
        this.steps = steps;
        this.updatedAt = Instant.now();
    }
}
