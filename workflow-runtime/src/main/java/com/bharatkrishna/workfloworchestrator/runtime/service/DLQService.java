package com.bharatkrishna.workfloworchestrator.runtime.service;

import com.bharatkrishna.workfloworchestrator.core.model.enums.ExecutionStatus;
import com.bharatkrishna.workfloworchestrator.core.model.enums.WorkflowStatus;
import com.bharatkrishna.workfloworchestrator.runtime.model.DeadLetterEntry;
import com.bharatkrishna.workfloworchestrator.runtime.model.StepExecution;
import com.bharatkrishna.workfloworchestrator.runtime.model.WorkflowExecution;
import com.bharatkrishna.workfloworchestrator.runtime.repository.ExecutionRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;
import java.util.Optional;

/**
 * Service for managing Dead Letter Queue (DLQ) operations.
 * Allows viewing failed steps and replaying them.
 */
public class DLQService {

    private static final Logger logger = LoggerFactory.getLogger(DLQService.class);
    private final ExecutionRepository repository;

    public DLQService(ExecutionRepository repository) {
        this.repository = repository;
    }

    public List<DeadLetterEntry> findAllDeadLetters() {
        return repository.findAllDeadLetters();
    }

    public Optional<DeadLetterEntry> findDeadLetter(String id) {
        return repository.findDeadLetter(id);
    }

    public void deleteDeadLetter(String id) {
        repository.deleteDeadLetter(id);
    }

    /**
     * Replays a failed step from the DLQ.
     * Resets the step status to PENDING and clears errors.
     * If the workflow was FAILED, resets it to RUNNING so the runner picks it up.
     */
    public void replayDeadLetter(String id) {
        repository.executeInTransaction(() -> {
            DeadLetterEntry entry = repository.findDeadLetter(id)
                    .orElseThrow(() -> new IllegalArgumentException("DLQ entry not found: " + id));

            logger.info("Replaying DLQ entry: {} for execution: {}, step: {}", id, entry.getExecutionId(), entry.getStepId());

            // 1. Reset Step Execution
            List<StepExecution> steps = repository.findStepExecutions(entry.getExecutionId());
            StepExecution step = steps.stream()
                    .filter(s -> s.getStepId().equals(entry.getStepId()))
                    .findFirst()
                    .orElseThrow(() -> new IllegalStateException("Step execution not found for DLQ entry: " + id));

            step.setStatus(ExecutionStatus.PENDING);
            step.setLastError(null);
            step.setRetryAt(null);
            // Reset attempts? If we reset to 0, it might retry again fully. 
            // If we keep attempts, it might fail immediately if logic checks attempts >= max.
            // Usually, manual replay implies "give it another fresh start".
            step.resetAttemptCount(); 
            
            repository.saveStepExecution(step);

            // 2. Reset Workflow Execution if needed
            WorkflowExecution workflow = repository.findWorkflowExecution(entry.getExecutionId())
                    .orElseThrow(() -> new IllegalStateException("Workflow execution not found for DLQ entry: " + id));

            if (workflow.getStatus() == WorkflowStatus.FAILED) {
                workflow.setStatus(WorkflowStatus.RUNNING);
                // We might want to clear completedAt if it was set
                workflow.setCompletedAt(null); 
                repository.saveWorkflowExecution(workflow);
            }

            // 3. Remove from DLQ
            repository.deleteDeadLetter(id);
            
            logger.info("Successfully replayed DLQ entry: {}", id);
        });
    }
}
