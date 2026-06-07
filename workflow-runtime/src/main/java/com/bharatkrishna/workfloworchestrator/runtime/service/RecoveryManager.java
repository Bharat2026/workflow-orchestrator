package com.bharatkrishna.workfloworchestrator.runtime.service;

import com.bharatkrishna.workfloworchestrator.core.engine.registry.WorkflowRegistry;
import com.bharatkrishna.workfloworchestrator.core.model.WorkflowDefinition;
import com.bharatkrishna.workfloworchestrator.runtime.model.WorkflowExecution;
import com.bharatkrishna.workfloworchestrator.runtime.repository.ExecutionRepository;

import java.util.List;
import java.util.logging.Logger;

/**
 * Handles automatic recovery of interrupted workflows on application startup.
 * It identifies workflows in a RUNNING state and triggers the engine to resume them.
 */
public class RecoveryManager {

    private static final Logger logger = Logger.getLogger(RecoveryManager.class.getName());
    
    private final DurableWorkflowEngine engine;
    private final ExecutionRepository repository;
    private final WorkflowRegistry registry;

    public RecoveryManager(DurableWorkflowEngine engine, ExecutionRepository repository, WorkflowRegistry registry) {
        this.engine = engine;
        this.repository = repository;
        this.registry = registry;
    }

    /**
     * Scans the database for RUNNING workflows and resumes them.
     * Technical Rationale: Ensures that a system crash doesn't leave workflows in a permanent "zombie" state.
     */
    public void recoverAll() {
        logger.info("Starting workflow recovery scan...");
        
        List<WorkflowExecution> runningExecutions = repository.findRunningExecutions();
        
        if (runningExecutions.isEmpty()) {
            logger.info("No interrupted workflows found to recover.");
            return;
        }

        logger.info(String.format("Found %d workflows to recover.", runningExecutions.size()));

        for (WorkflowExecution execution : runningExecutions) {
            registry.getDefinition(execution.getWorkflowId(), execution.getVersion())
                .ifPresentOrElse(
                    definition -> resumeExecution(definition, execution),
                    () -> logger.severe(String.format("Cannot recover execution %s: Workflow definition '%s' (v%d) not found in registry.", 
                        execution.getExecutionId(), execution.getWorkflowId(), execution.getVersion()))
                );
        }
        
        logger.info("Workflow recovery scan completed.");
    }

    private void resumeExecution(WorkflowDefinition definition, WorkflowExecution execution) {
        try {
            logger.info(String.format("Resuming workflow: [ExecutionId=%s, WorkflowId=%s]", 
                execution.getExecutionId(), execution.getWorkflowId()));
            
            // Re-trigger the engine to continue from where it left off
            engine.resume(definition, execution.getExecutionId());
            
        } catch (Exception e) {
            logger.severe(String.format("Failed to resume execution %s: %s", 
                execution.getExecutionId(), e.getMessage()));
        }
    }
}
