package com.bharatkrishna.workfloworchestrator.runtime.repository.impl;

import com.bharatkrishna.workfloworchestrator.runtime.repository.ExecutionRepository;
import com.bharatkrishna.workfloworchestrator.runtime.model.DeadLetterEntry;
import com.bharatkrishna.workfloworchestrator.runtime.model.ExecutionAuditLog;
import com.bharatkrishna.workfloworchestrator.runtime.model.StepExecution;
import com.bharatkrishna.workfloworchestrator.runtime.model.WorkflowExecution;
import com.bharatkrishna.workfloworchestrator.core.model.enums.WorkflowStatus;

import java.time.Instant;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

/**
 * In-memory implementation of ExecutionRepository.
 * Useful for testing and simple runtime setups.
 */
public class InMemoryExecutionRepository implements ExecutionRepository {

    private final Map<String, WorkflowExecution> executions = new ConcurrentHashMap<>();
    private final Map<String, List<StepExecution>> stepExecutions = new ConcurrentHashMap<>();
    private final List<DeadLetterEntry> deadLetters = Collections.synchronizedList(new ArrayList<>());
    private final List<ExecutionAuditLog> auditLogs = Collections.synchronizedList(new ArrayList<>());

    @Override
    public void saveDeadLetter(StepExecution step, Throwable error) {
        String id = UUID.randomUUID().toString();
        String errorMessage = error != null ? error.getMessage() : "Unknown error";
        String stackTrace = "";
        if (error != null) {
            java.io.StringWriter sw = new java.io.StringWriter();
            java.io.PrintWriter pw = new java.io.PrintWriter(sw);
            error.printStackTrace(pw);
            stackTrace = sw.toString();
        }
        
        deadLetters.add(new DeadLetterEntry(
                id,
                step.getExecutionId(),
                step.getStepId(),
                errorMessage,
                stackTrace,
                Instant.now()
        ));
    }

    @Override
    public List<DeadLetterEntry> findAllDeadLetters() {
        return new ArrayList<>(deadLetters);
    }

    @Override
    public Optional<DeadLetterEntry> findDeadLetter(String id) {
        return deadLetters.stream()
                .filter(entry -> entry.getId().equals(id))
                .findFirst();
    }

    @Override
    public void deleteDeadLetter(String id) {
        deadLetters.removeIf(entry -> entry.getId().equals(id));
    }

    @Override
    public void saveWorkflowExecution(WorkflowExecution execution) {
        executions.put(execution.getExecutionId(), execution);
    }

    @Override
    public Optional<WorkflowExecution> findWorkflowExecution(String executionId) {
        WorkflowExecution execution = executions.get(executionId);
        if (execution != null) {
            // Populate step executions to match JDBC behavior
            List<StepExecution> steps = stepExecutions.get(executionId);
            if (steps != null) {
                // System.out.println("DEBUG: Repo found " + steps.size() + " steps for " + executionId);
                execution.setStepExecutions(steps);
            } else {
                // System.out.println("DEBUG: Repo found NO steps for " + executionId);
            }
        }
        return Optional.ofNullable(execution);
    }

    @Override
    public void saveStepExecution(StepExecution stepExecution) {
        String executionId = stepExecution.getExecutionId();
        if (executionId == null) {
            return;
        }
        
        List<StepExecution> list = stepExecutions.computeIfAbsent(executionId, k -> new ArrayList<>());
        
        synchronized (list) {
            boolean updated = false;
            for (int i = 0; i < list.size(); i++) {
                if (list.get(i).getStepId().equals(stepExecution.getStepId())) {
                    list.set(i, stepExecution);
                    updated = true;
                    break;
                }
            }
            
            if (!updated) {
                list.add(stepExecution);
            }
        }
    }

    @Override
    public List<StepExecution> findStepExecutions(String executionId) {
        List<StepExecution> list = stepExecutions.get(executionId);
        if (list == null) {
            return Collections.emptyList();
        }
        synchronized (list) {
            return new ArrayList<>(list);
        }
    }

    @Override
    public List<WorkflowExecution> findRunningExecutions() {
        return executions.values().stream()
                .filter(e -> e.getStatus() == WorkflowStatus.RUNNING || e.getStatus() == WorkflowStatus.CREATED)
                .collect(Collectors.toList());
    }

    @Override
    public List<WorkflowExecution> findAllExecutions() {
        return new ArrayList<>(executions.values());
    }

    @Override
    public Optional<WorkflowExecution> findByIdempotencyKey(String idempotencyKey) {
        if (idempotencyKey == null) {
            return Optional.empty();
        }
        return executions.values().stream()
                .filter(e -> idempotencyKey.equals(e.getIdempotencyKey()))
                .findFirst();
    }

    @Override
    public void executeInTransaction(Runnable action) {
        // No-op for in-memory, just run
        action.run();
    }

    @Override
    public Optional<WorkflowExecution> pollAndLockNextExecution(String workerId, java.time.Duration lockDuration) {
        synchronized (executions) {
            java.time.Instant now = java.time.Instant.now();
            return executions.values().stream()
                    .filter(e -> (e.getStatus() == WorkflowStatus.CREATED || e.getStatus() == WorkflowStatus.RUNNING || e.getStatus() == WorkflowStatus.IN_PROGRESS))
                    .filter(e -> e.getLockedBy() == null || (e.getLockExpiration() != null && e.getLockExpiration().isBefore(now)))
                    .min(Comparator.comparing(WorkflowExecution::getStartedAt))
                    .map(e -> {
                        e.setLockedBy(workerId);
                        e.setLockExpiration(now.plus(lockDuration));
                        e.setStatus(WorkflowStatus.IN_PROGRESS);
                        return e;
                    });
        }
    }

    @Override
    public boolean extendLock(String executionId, String workerId, java.time.Duration duration) {
        synchronized (executions) {
            WorkflowExecution e = executions.get(executionId);
            if (e != null && workerId.equals(e.getLockedBy()) && e.getStatus() == WorkflowStatus.IN_PROGRESS) {
                e.setLockExpiration(java.time.Instant.now().plus(duration));
                return true;
            }
            return false;
        }
    }

    @Override
    public void saveAuditLog(ExecutionAuditLog auditLog) {
        auditLogs.add(auditLog);
    }
}
