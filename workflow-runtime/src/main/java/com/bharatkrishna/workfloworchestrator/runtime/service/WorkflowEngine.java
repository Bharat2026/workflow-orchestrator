package com.bharatkrishna.workfloworchestrator.runtime.service;

import com.bharatkrishna.workfloworchestrator.core.model.WorkflowDefinition;
import com.bharatkrishna.workfloworchestrator.runtime.model.WorkflowExecution;

public interface WorkflowEngine {

    // Start workflow execution
    WorkflowExecution start(WorkflowDefinition definition);

    // Start workflow execution with idempotency key
    WorkflowExecution start(WorkflowDefinition definition, String idempotencyKey);

    // Execute next step
    void executeNextStep(WorkflowDefinition definition, WorkflowExecution execution);
}
