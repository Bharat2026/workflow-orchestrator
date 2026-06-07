package com.bharatkrishna.workfloworchestrator.api.service;

import com.bharatkrishna.workfloworchestrator.api.dto.StepExecutionResponse;
import com.bharatkrishna.workfloworchestrator.api.dto.WorkflowDefinitionRequest;
import com.bharatkrishna.workfloworchestrator.api.dto.WorkflowDefinitionResponse;
import com.bharatkrishna.workfloworchestrator.api.dto.WorkflowExecutionResponse;
import com.bharatkrishna.workfloworchestrator.api.mapper.WorkflowMapper;
import com.bharatkrishna.workfloworchestrator.core.engine.registry.WorkflowRegistry;
import com.bharatkrishna.workfloworchestrator.core.exception.OptimisticLockingFailureException;
import com.bharatkrishna.workfloworchestrator.core.model.StepTransition;
import com.bharatkrishna.workfloworchestrator.core.model.WorkflowDefinition;
import com.bharatkrishna.workfloworchestrator.core.model.WorkflowStep;
import com.bharatkrishna.workfloworchestrator.core.model.enums.StepType;
import com.bharatkrishna.workfloworchestrator.core.model.enums.WorkflowStatus;
import com.bharatkrishna.workfloworchestrator.runtime.model.StepExecution;
import com.bharatkrishna.workfloworchestrator.runtime.model.WorkflowExecution;
import com.bharatkrishna.workfloworchestrator.runtime.repository.ExecutionRepository;
import com.bharatkrishna.workfloworchestrator.runtime.service.DurableWorkflowEngine;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Adapter service that exposes the core workflow engine to the API layer.
 * Handles mapping between API DTOs and internal domain models.
 */
public class WorkflowEngineAdapter {

    private static final Logger logger = LoggerFactory.getLogger(WorkflowEngineAdapter.class);

    private final DurableWorkflowEngine engine;
    private final WorkflowRegistry registry;
    private final ExecutionRepository repository;
    private final WorkflowMapper mapper;

    public WorkflowEngineAdapter(DurableWorkflowEngine engine, WorkflowRegistry registry, ExecutionRepository repository, WorkflowMapper mapper) {
        this.engine = engine;
        this.registry = registry;
        this.repository = repository;
        this.mapper = mapper;
    }

    public Optional<WorkflowDefinitionResponse> registerWorkflow(WorkflowDefinitionRequest request) {
        // Map DTO to Domain Model
        List<WorkflowStep> steps = request.steps().stream()
                .map(s -> {
                    Long timeout = null;
                    if (s.config() != null) {
                        Object val = s.config().get("timeoutSeconds");
                        if (val instanceof Number) {
                            timeout = ((Number) val).longValue();
                        }
                    }
                    return new WorkflowStep(
                            s.id(),
                            s.name(),
                            s.type(),
                            s.config(),
                            null,
                            null,
                            timeout
                    );
                })
                .collect(Collectors.toList());

        List<StepTransition> transitions = request.transitions().stream()
                .map(t -> new StepTransition(t.fromStepId(), t.toStepId())) // Default condition for now
                .collect(Collectors.toList());

        // Assuming first step is the start step for Phase 1 simplicity
        String startStepId = steps.isEmpty() ? null : steps.get(0).getStepId();

        WorkflowDefinition definition = new WorkflowDefinition(
                request.name(),
                steps,
                transitions,
                startStepId
        );
        
        // Register in Core Engine
        WorkflowDefinition registered = registry.register(definition);

        // Map back to Response DTO
        return Optional.of(new WorkflowDefinitionResponse(
                registered.getName(), // Using name as ID for Phase 1
                registered.getName(),
                registered.getVersion(), // Use the actual assigned version
                Instant.now(),
                request.steps()
        ));
    }

    public void deprecateWorkflow(String name, int version) {
        registry.deprecate(name, version);
    }

    public boolean pauseWorkflow(String executionId) {
        try {
            engine.pauseExecution(executionId);
            return true;
        } catch (IllegalArgumentException e) {
            return false; // Not found
        } catch (IllegalStateException e) {
            throw e; // Terminal state or invalid transition
        }
    }

    public boolean resumeWorkflow(String executionId) {
        try {
            engine.resumeExecution(executionId);
            return true;
        } catch (IllegalArgumentException e) {
            return false; // Not found
        } catch (IllegalStateException e) {
            throw e; // Not paused
        }
    }

    public Optional<WorkflowExecutionResponse> startWorkflow(String workflowName) {
        return startWorkflow(workflowName, null);
    }

    public Optional<WorkflowExecutionResponse> startWorkflow(String workflowName, String idempotencyKey) {
        Optional<WorkflowDefinition> definitionOpt = registry.getDefinition(workflowName);
        if (definitionOpt.isEmpty()) {
            return Optional.empty();
        }

        WorkflowDefinition definition = definitionOpt.get();
        WorkflowExecution execution = engine.start(definition, idempotencyKey);

        // Phase 2: Async execution
        // The engine only creates the execution record (status: CREATED).
        // The background WorkflowRunner will pick it up and drive it forward.
        logger.info("Workflow execution started (Async). ExecutionId: {}, Status: {}", execution.getExecutionId(), execution.getStatus());

        return Optional.of(mapToResponse(execution));
    }

    public Optional<WorkflowExecutionResponse> getExecution(String executionId) {
        return repository.findWorkflowExecution(executionId)
                .map(this::mapToResponse);
    }

    public boolean cancelWorkflow(String executionId) {
        try {
            engine.cancel(executionId);
            return true;
        } catch (IllegalArgumentException e) {
            return false;
        } catch (IllegalStateException e) {
            // Already completed or failed, return true as "job is done/stopped" or false?
            // Usually if we want to cancel and it's already done, it's a "success" in terms of "ensure it's not running".
            // But for API feedback, 409 Conflict might be better if we want to be strict.
            // Let's propagate exception or handle it.
            // For now, let's assume if it fails state check, we return false (or throw).
            throw e;
        }
    }

    public List<WorkflowExecutionResponse> getAllExecutions() {
        return repository.findAllExecutions().stream()
                .map(this::mapToResponse)
                .collect(Collectors.toList());
    }

    private WorkflowExecutionResponse mapToResponse(WorkflowExecution execution) {
        List<StepExecution> steps = repository.findStepExecutions(execution.getExecutionId());
        return mapper.toExecutionResponse(execution, steps);
    }
}
