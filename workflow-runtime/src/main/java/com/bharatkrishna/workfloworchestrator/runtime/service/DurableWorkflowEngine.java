package com.bharatkrishna.workfloworchestrator.runtime.service;

import com.bharatkrishna.workfloworchestrator.core.model.RetryConfig;
import com.bharatkrishna.workfloworchestrator.core.context.StepResult;
import com.bharatkrishna.workfloworchestrator.core.model.WorkflowDefinition;
import com.bharatkrishna.workfloworchestrator.core.model.WorkflowStep;
import com.bharatkrishna.workfloworchestrator.core.model.enums.ExecutionStatus;
import com.bharatkrishna.workfloworchestrator.core.model.enums.WorkflowStatus;
import com.bharatkrishna.workfloworchestrator.core.executor.StepExecutor;
import com.bharatkrishna.workfloworchestrator.core.context.StepContext;
import com.bharatkrishna.workfloworchestrator.core.engine.transition.TransitionResolver;
import com.bharatkrishna.workfloworchestrator.core.util.DagHelper;
import com.bharatkrishna.workfloworchestrator.runtime.model.StepExecution;
import com.bharatkrishna.workfloworchestrator.runtime.model.WorkflowExecution;
import com.bharatkrishna.workfloworchestrator.runtime.model.ExecutionContext;
import com.bharatkrishna.workfloworchestrator.runtime.repository.ExecutionRepository;
import com.bharatkrishna.workfloworchestrator.runtime.repository.ExecutionContextRepository;
import com.bharatkrishna.workfloworchestrator.runtime.adapter.ExecutionContextManager;
import com.bharatkrishna.workfloworchestrator.runtime.adapter.WorkflowContextAdapter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Instant;
import java.util.*;
import java.util.stream.Collectors;

/**
 * V3 Durable Workflow Engine (Enhanced with Execution Context).
 * Adheres to V1 goals: restart-safe, failure-aware, and persistent.
 * Every state transition is persisted to the ExecutionRepository.
 * V3.4 Enhancement: Now manages workflow-level ExecutionContext for data flow between steps.
 */
public class DurableWorkflowEngine implements WorkflowEngine {

    private static final Logger logger = LoggerFactory.getLogger(DurableWorkflowEngine.class);

    private final ExecutionRepository repository;
    private final ExecutionContextRepository contextRepository;
    private final ExecutionContextManager contextManager;
    private final StepExecutor stepExecutor;
    private final TransitionResolver transitionResolver;
    private final List<ExecutionEventListener> listeners;
    private final java.util.concurrent.ExecutorService executorService;

    // Backward-compatible constructors (for existing tests)
    public DurableWorkflowEngine(ExecutionRepository repository, StepExecutor stepExecutor, TransitionResolver transitionResolver, List<ExecutionEventListener> listeners) {
        this(repository, null, stepExecutor, transitionResolver, listeners);
    }

    public DurableWorkflowEngine(ExecutionRepository repository, StepExecutor stepExecutor, TransitionResolver transitionResolver, List<ExecutionEventListener> listeners, java.util.concurrent.ExecutorService executorService) {
        this(repository, null, stepExecutor, transitionResolver, listeners, executorService);
    }

    // New constructors with ExecutionContextRepository (Phase 2+)
    public DurableWorkflowEngine(ExecutionRepository repository, ExecutionContextRepository contextRepository, StepExecutor stepExecutor, TransitionResolver transitionResolver, List<ExecutionEventListener> listeners) {
        this(repository, contextRepository, stepExecutor, transitionResolver, listeners, java.util.concurrent.Executors.newCachedThreadPool());
    }

    public DurableWorkflowEngine(ExecutionRepository repository, ExecutionContextRepository contextRepository, StepExecutor stepExecutor, TransitionResolver transitionResolver, List<ExecutionEventListener> listeners, java.util.concurrent.ExecutorService executorService) {
        this.repository = repository;
        this.contextRepository = contextRepository;
        this.contextManager = new ExecutionContextManager(contextRepository);
        this.stepExecutor = stepExecutor;
        this.transitionResolver = transitionResolver;
        this.listeners = listeners != null ? listeners : new ArrayList<>();
        this.executorService = executorService;
    }

    public void addEventListener(ExecutionEventListener listener) {
        this.listeners.add(listener);
    }

    @Override
    public WorkflowExecution start(WorkflowDefinition definition) {
        return start(definition, null);
    }

    @Override
    public WorkflowExecution start(WorkflowDefinition definition, String idempotencyKey) {
        // Validation: DAG Check
        DagHelper.validateDag(definition);

        if (idempotencyKey != null) {
            java.util.Optional<WorkflowExecution> existing = repository.findByIdempotencyKey(idempotencyKey);
            if (existing.isPresent()) {
                return existing.get();
            }
        }

        // Identify start steps (DAG: steps with no dependencies)
        List<String> startStepIds = DagHelper.getExecutableSteps(definition, Collections.emptySet(), Collections.emptySet());
        
        if (startStepIds.isEmpty()) {
             if (definition.getStartStepId() != null) {
                 startStepIds = new ArrayList<>();
                 startStepIds.add(definition.getStartStepId());
             } else {
                 throw new IllegalArgumentException("No executable start steps found in workflow definition");
             }
        }

        String primaryStartStepId = startStepIds.get(0);
        
        WorkflowExecution execution = new WorkflowExecution(
                definition.getName(),
                definition.getVersion(),
                primaryStartStepId,
                idempotencyKey
        );
        
        // Do not mark start steps as active yet. Let executeNextStep() handle scheduling.
        // for (String stepId : startStepIds) {
        //    execution.addActiveStepId(stepId);
        // }

        // Rule 2.3: Persist initial state
        try {
            repository.saveWorkflowExecution(execution);
        } catch (Exception e) {
            // Handle race condition where another thread/node inserted with same key just now
            if (idempotencyKey != null) {
                java.util.Optional<WorkflowExecution> race = repository.findByIdempotencyKey(idempotencyKey);
                if (race.isPresent()) {
                    return race.get();
                }
            }
            throw e;
        }
        
        // V3.4: Initialize execution context for data flow between steps
        contextManager.initializeContext(execution.getExecutionId(), execution.getWorkflowId());
        logger.debug("Initialized execution context for workflow '{}'", execution.getWorkflowId());
        
        listeners.forEach(l -> l.onWorkflowStarted(execution));
        
        return execution;
    }

    @Override
    public void executeNextStep(WorkflowDefinition definition, WorkflowExecution execution) {
        List<String> stepsToRun = new ArrayList<>();

        repository.executeInTransaction(() -> {
            WorkflowExecution latest = repository.findWorkflowExecution(execution.getExecutionId())
                    .orElse(execution);
            
            if (latest.getStatus() == WorkflowStatus.COMPLETED || latest.getStatus() == WorkflowStatus.FAILED || latest.getStatus() == WorkflowStatus.CANCELLED || latest.getStatus() == WorkflowStatus.PAUSED) {
                return;
            }

            if (latest.getStatus() == WorkflowStatus.CREATED) {
                latest.setStatus(WorkflowStatus.RUNNING);
                repository.saveWorkflowExecution(latest);
            }

            Set<String> completedStepIds = latest.getStepExecutions().stream()
                    .filter(se -> se.getStatus() == ExecutionStatus.COMPLETED)
                    .map(StepExecution::getStepId)
                    .collect(Collectors.toSet());
            
            Set<String> runningStepIds = latest.getStepExecutions().stream()
                    .filter(se -> se.getStatus() == ExecutionStatus.RUNNING || se.getStatus() == ExecutionStatus.PENDING)
                    .map(StepExecution::getStepId)
                    .collect(Collectors.toSet());
            
            // Defensive cleanup: remove any completed steps from activeStepIds
            // (in case processStep removal didn't persist or there was a stale load)
            List<String> toRemove = new ArrayList<>();
            for (String stepId : latest.getActiveStepIds()) {
                if (completedStepIds.contains(stepId)) {
                    toRemove.add(stepId);
                }
            }
            for (String stepId : toRemove) {
                latest.removeActiveStepId(stepId);
                System.out.println("DEBUG: Cleaned up completed step from activeStepIds: " + stepId);
            }
            if (!toRemove.isEmpty()) {
                repository.saveWorkflowExecution(latest);
            }
            
            List<String> nextExecutableSteps = DagHelper.getExecutableSteps(definition, completedStepIds, runningStepIds);
            
            // Concurrency Control (Simple fixed limit for now)
            int maxConcurrency = 5;
            int currentRunning = runningStepIds.size();

            // Retry-ready failed steps
            Map<String, WorkflowStep> stepIndex = definition.getSteps().stream()
                    .collect(Collectors.toMap(WorkflowStep::getStepId, s -> s));
            Instant now = Instant.now();
            for (StepExecution se : latest.getStepExecutions()) {
                if (currentRunning >= maxConcurrency) break;
                if (se.getStatus() == ExecutionStatus.FAILED && se.getRetryAt() != null) {
                    boolean ready = !se.getRetryAt().isAfter(now);
                    System.out.println("DEBUG: Checking retry for " + se.getStepId() + ". RetryAt: " + se.getRetryAt() + ", Now: " + now + ", Ready: " + ready);
                    if (ready) {
                        WorkflowStep ws = stepIndex.get(se.getStepId());
                        RetryConfig rc = ws != null ? ws.getRetryConfig() : null;
                        if (rc != null && se.getAttemptCount() < rc.getMaxAttempts()) {
                            if (!latest.getActiveStepIds().contains(se.getStepId())) {
                                latest.addActiveStepId(se.getStepId());
                            }
                            // Mark PENDING for pickup
                            se.setStatus(ExecutionStatus.PENDING);
                            repository.saveStepExecution(se);
                            stepsToRun.add(se.getStepId());
                            currentRunning++;
                        }
                    }
                }
            }

            // First, pick up any already PENDING steps to run
            System.out.println("DEBUG: Loop 1 - picking up existing PENDING steps. Current stepExecutions: " + latest.getStepExecutions().size());
            for (StepExecution se : latest.getStepExecutions()) {
                if (currentRunning >= maxConcurrency) break;
                if (se.getStatus() == ExecutionStatus.PENDING) {
                    String stepId = se.getStepId();
                    System.out.println("DEBUG: Loop 1 - found PENDING step: " + stepId);
                    if (!latest.getActiveStepIds().contains(stepId)) {
                        latest.addActiveStepId(stepId);
                    }
                    stepsToRun.add(stepId);
                    currentRunning++;
                }
            }

            for (String stepId : nextExecutableSteps) {
                if (stepsToRun.contains(stepId)) continue;
                System.out.println("DEBUG: Processing executable step " + stepId);

                StepExecution stepExecution = latest.getStepExecutions().stream()
                        .filter(se -> se.getStepId().equals(stepId))
                        .max(Comparator.comparing(StepExecution::getStartedAt))
                        .orElse(null);

                if (stepExecution != null && stepExecution.getStatus() == ExecutionStatus.FAILED) {
                    System.out.println("DEBUG: Skipping FAILED step " + stepId + " in DAG loop (waiting for retry logic)");
                    continue; // Let retry logic handle FAILED steps
                }

                if (stepExecution == null) {
                    System.out.println("DEBUG: Creating new StepExecution for " + stepId + ". Active steps before: " + latest.getActiveStepIds());
                    stepExecution = new StepExecution(stepId, latest.getExecutionId());
                    latest.addStepExecution(stepExecution);
                    System.out.println("DEBUG: Created and added to latest. Active steps after: " + latest.getActiveStepIds());
                }
                
                boolean needsScheduling = false;
                if (stepExecution.getStatus() == ExecutionStatus.PENDING) {
                    // Check if it's already active/running
                    if (!latest.getActiveStepIds().contains(stepId)) {
                        needsScheduling = true;
                    }
                } else if (stepExecution.getStatus() != ExecutionStatus.COMPLETED && 
                           stepExecution.getStatus() != ExecutionStatus.RUNNING) {
                    needsScheduling = true;
                }

                if (needsScheduling) {
                     System.out.println("DEBUG: Scheduling step " + stepId + " (Status: " + stepExecution.getStatus() + ")");
                     if (!latest.getActiveStepIds().contains(stepId)) {
                         latest.addActiveStepId(stepId);
                     }
                     stepExecution.setStatus(ExecutionStatus.PENDING);
                     repository.saveStepExecution(stepExecution);
                     stepsToRun.add(stepId);
                     currentRunning++;
                } else {
                    System.out.println("DEBUG: Step " + stepId + " doesn't need scheduling (active or completed). Status: " + stepExecution.getStatus() + ", In activeStepIds: " + latest.getActiveStepIds().contains(stepId));
                }
            }
            
            if (latest.getActiveStepIds().isEmpty() && runningStepIds.isEmpty() && stepsToRun.isEmpty()) {
                logger.info("Checking completion for execution {}. Active: {}, Running: {}, ToRun: {}", 
                        latest.getExecutionId(), latest.getActiveStepIds(), runningStepIds, stepsToRun);
                System.out.println("DEBUG: Checking completion. Active: " + latest.getActiveStepIds() + ", Running: " + runningStepIds + ", ToRun: " + stepsToRun);
                
                boolean allCompleted = definition.getSteps().stream()
                        .map(WorkflowStep::getStepId)
                        .allMatch(completedStepIds::contains);
                
                System.out.println("DEBUG: All completed? " + allCompleted + ". CompletedSteps: " + completedStepIds);

                if (allCompleted) {
                    logger.info("Workflow {} COMPLETED", latest.getExecutionId());
                    latest.setStatus(WorkflowStatus.COMPLETED);
                    latest.setCompletedAt(Instant.now());
                    repository.saveWorkflowExecution(latest);
                    listeners.forEach(l -> l.onWorkflowCompleted(latest));
                } else {
                    logger.info("Workflow {} FAILED (Incomplete steps)", latest.getExecutionId());
                    latest.setStatus(WorkflowStatus.FAILED);
                    latest.setFailureReason("Workflow execution stopped with incomplete steps");
                    latest.setCompletedAt(Instant.now());
                    repository.saveWorkflowExecution(latest);
                    listeners.forEach(l -> l.onWorkflowFailed(latest, latest.getFailureReason()));
                }
                return;
            } else {
                logger.debug("Workflow {} continuing. Active: {}, Running: {}, ToRun: {}", 
                        latest.getExecutionId(), latest.getActiveStepIds(), runningStepIds, stepsToRun);
                System.out.println("DEBUG: Workflow continuing. Active: " + latest.getActiveStepIds() + ", Running: " + runningStepIds + ", ToRun: " + stepsToRun);
            }
            
            repository.saveWorkflowExecution(latest);
        });

        System.out.println("DEBUG: Steps to run: " + stepsToRun);
        for (String stepId : stepsToRun) {
            System.out.println("DEBUG: Submitting step " + stepId + " to executor");
            executorService.submit(() -> processStep(definition, execution.getExecutionId(), stepId));
        }
    }

    private void processStep(WorkflowDefinition definition, String executionId, String currentStepId) {
        System.out.println("DEBUG: processStep called for " + currentStepId + " in execution " + executionId);
        // 1. Prepare Execution (Transaction)
        StepExecution stepExecution = new StepExecution(currentStepId, executionId); // Placeholder
        WorkflowStep currentStep = definition.getSteps().stream()
                .filter(step -> step.getStepId().equals(currentStepId))
                .findFirst()
                .orElse(null);

        if (currentStep == null) {
            // Log error, maybe fail workflow?
            logger.error("Step not found: " + currentStepId);
            return;
        }

        try {
            // Transaction: Load state, check retry, set RUNNING
            boolean shouldExecute = false;
            // Use an array to extract variables from lambda
            final StepExecution[] stepExecRef = new StepExecution[1];
            final WorkflowExecution[] workflowExecRef = new WorkflowExecution[1];
            
            // We need a way to get the result of the transaction.
            // Since executeInTransaction is void, we can use a wrapper or AtomicReference, but exceptions are tricky.
            // Let's assume we can do it.
            
            repository.executeInTransaction(() -> {
                WorkflowExecution execution = repository.findWorkflowExecution(executionId).orElseThrow();
                workflowExecRef[0] = execution;
                
                StepExecution exec = execution.getStepExecutions().stream()
                        .filter(se -> se.getStepId().equals(currentStepId))
                        .max(Comparator.comparing(StepExecution::getStartedAt))
                        .orElseThrow();
                stepExecRef[0] = exec;
                
                // Retry Check
                if (exec.getStatus() == ExecutionStatus.FAILED && exec.getRetryAt() != null) {
                    if (Instant.now().isBefore(exec.getRetryAt())) {
                        return; // Not ready yet
                    }
                }
                
                if (exec.getStatus() == ExecutionStatus.COMPLETED) return;
                
                exec.setStatus(ExecutionStatus.RUNNING);
                exec.incrementAttemptCount();
                repository.saveStepExecution(exec);
                listeners.forEach(l -> l.onStepStarted(exec));
            });
            
            stepExecution = stepExecRef[0];
            if (stepExecution == null || stepExecution.getStatus() != ExecutionStatus.RUNNING) {
                return; // Skipped execution
            }

            final StepExecution finalStepExecution = stepExecution;

            // 2. Execute (No Transaction)
            // V3.4: Load execution context via ExecutionContextManager (with retry logic)
            ExecutionContext executionContext = null;
            WorkflowContextAdapter contextAdapter = null;
            try {
                executionContext = contextManager.loadOrCreateContext(executionId, workflowExecRef[0].getWorkflowId());
                contextAdapter = contextManager.createAdapter(executionContext, currentStepId);
            } catch (Exception e) {
                logger.warn("Failed to load or create execution context via ExecutionContextManager, continuing without it", e);
                // Continue without execution context - backward compatibility
            }

            StepContext context = new StepContext() {
                @Override
                public String getWorkflowId() { return workflowExecRef[0].getWorkflowId(); }
                @Override
                public String getStepId() { return currentStepId; }
                @Override
                public Map<String, Object> getInput() {
                    Map<String, Object> input = new HashMap<>();
                    if (currentStep.getDependsOn() != null) {
                        for (String parentId : currentStep.getDependsOn()) {
                            workflowExecRef[0].getStepOutput(parentId).forEach(input::put);
                        }
                    }
                    return input;
                }
                @Override
                public int getAttemptCount() { return finalStepExecution.getAttemptCount(); }
            };

            StepResult result;
            Throwable failureCause = null;
            try {
                System.out.println("DEBUG: About to execute step " + currentStepId + " with executor");
                result = stepExecutor.execute(currentStep, context, executionContext);
                System.out.println("DEBUG: Step " + currentStepId + " executed. Status: " + result.getStatus());
            } catch (Throwable e) {
                System.out.println("DEBUG: Step " + currentStepId + " threw exception: " + e.getMessage());
                result = StepResult.failure(e.getMessage());
                failureCause = e;
            }

            // V3.4: Record step output in context and save with retry logic
            if (result.getStatus() == ExecutionStatus.COMPLETED && result.getOutput() != null) {
                try {
                    if (executionContext != null) {
                        contextManager.recordStepOutput(executionContext, currentStepId, result.getOutput());
                        contextManager.saveContextWithRetry(executionContext);
                        logger.debug("Recorded and saved step output for '{}' in execution context", currentStepId);
                    }
                } catch (Exception e) {
                    logger.warn("Failed to save execution context after step completion, continuing", e);
                    // Continue without saving context - step already completed, can recover later
                }
            }

            // 3. Complete (Transaction)
            final StepResult finalResult = result;
            final Throwable finalFailureCause = failureCause;
            repository.executeInTransaction(() -> {
                WorkflowExecution execution = repository.findWorkflowExecution(executionId).orElseThrow();
                StepExecution exec = execution.getStepExecutions().stream()
                        .filter(se -> se.getStepId().equals(currentStepId))
                        .max(Comparator.comparing(StepExecution::getStartedAt))
                        .orElseThrow();
                
                if (finalResult.getStatus() == ExecutionStatus.COMPLETED) {
                    exec.setStatus(ExecutionStatus.COMPLETED);
                    exec.setCompletedAt(Instant.now());
                    exec.setOutput(finalResult.getOutput());
                    repository.saveStepExecution(exec);
                    
                    execution.removeActiveStepId(currentStepId);
                    repository.saveWorkflowExecution(execution);
                    listeners.forEach(l -> l.onStepCompleted(exec));
                    
                } else if (finalResult.getStatus() == ExecutionStatus.RUNNING || finalResult.getStatus() == ExecutionStatus.PENDING) {
                    exec.setStatus(finalResult.getStatus());
                    repository.saveStepExecution(exec);
                } else {
                    handleStepFailure(execution, exec, finalResult.getErrorMessage(), finalFailureCause, currentStep.getRetryConfig());
                }
            });

            // Schedule follow-up steps (do not execute here)
            repository.executeInTransaction(() -> {
                WorkflowExecution latest = repository.findWorkflowExecution(executionId).orElseThrow();
                
                if (latest.getStatus() == WorkflowStatus.COMPLETED || latest.getStatus() == WorkflowStatus.FAILED || latest.getStatus() == WorkflowStatus.CANCELLED || latest.getStatus() == WorkflowStatus.PAUSED) {
                    return;
                }
                
                Set<String> completedStepIds = latest.getStepExecutions().stream()
                        .filter(se -> se.getStatus() == ExecutionStatus.COMPLETED)
                        .map(StepExecution::getStepId)
                        .collect(Collectors.toSet());
                
                Set<String> runningStepIds = latest.getStepExecutions().stream()
                        .filter(se -> se.getStatus() == ExecutionStatus.RUNNING || se.getStatus() == ExecutionStatus.PENDING)
                        .map(StepExecution::getStepId)
                        .collect(Collectors.toSet());
                
                List<String> nextExecutableSteps = DagHelper.getExecutableSteps(definition, completedStepIds, runningStepIds);
                
                for (String stepId : nextExecutableSteps) {
                    StepExecution se = latest.getStepExecutions().stream()
                            .filter(x -> x.getStepId().equals(stepId))
                            .max(Comparator.comparing(StepExecution::getStartedAt))
                            .orElse(null);
                    
                    if (se == null) {
                        se = new StepExecution(stepId, latest.getExecutionId());
                        latest.addStepExecution(se);
                    }
                    
                    if (se.getStatus() != ExecutionStatus.COMPLETED && se.getStatus() != ExecutionStatus.RUNNING) {
                        if (!latest.getActiveStepIds().contains(stepId)) {
                            latest.addActiveStepId(stepId);
                        }
                        se.setStatus(ExecutionStatus.PENDING);
                        repository.saveStepExecution(se);
                    }
                }
                
                repository.saveWorkflowExecution(latest);
            });

        } catch (Exception e) {
            logger.error("Error processing step " + currentStepId, e);
            // Fallback failure handling
            try {
                repository.executeInTransaction(() -> {
                     WorkflowExecution execution = repository.findWorkflowExecution(executionId).orElseThrow();
                     StepExecution exec = execution.getStepExecutions().stream()
                            .filter(se -> se.getStepId().equals(currentStepId))
                            .max(Comparator.comparing(StepExecution::getStartedAt))
                            .orElse(new StepExecution(currentStepId, executionId));
                     handleStepFailure(execution, exec, e.getMessage(), e, currentStep.getRetryConfig());
                });
            } catch (Exception ex) {
                logger.error("Critical error saving failure for step " + currentStepId, ex);
            }
        }
    }

    private void handleStepFailure(WorkflowExecution execution, StepExecution stepExecution, String errorMessage, Throwable cause, RetryConfig retryConfig) {
        stepExecution.setStatus(ExecutionStatus.FAILED);
        stepExecution.setLastError(errorMessage);
        
        boolean isRetryable = shouldRetry(cause, retryConfig);
        System.out.println("DEBUG: handleStepFailure called for " + stepExecution.getStepId() + ". Retryable: " + isRetryable + ", RetryConfig: " + (retryConfig != null));

        // Retry Logic (Simplified)
        if (isRetryable && retryConfig != null && stepExecution.getAttemptCount() < retryConfig.getMaxAttempts()) {
             // Schedule retry
             long delay = retryConfig.getInitialIntervalMillis(); // + backoff logic
             stepExecution.setRetryAt(Instant.now().plusMillis(delay));
             System.out.println("DEBUG: Scheduled retry for " + stepExecution.getStepId() + ". Delay: " + delay + "ms. RetryAt: " + stepExecution.getRetryAt());
             logger.info("Scheduled retry for step {} at {} (delay: {}ms)", stepExecution.getStepId(), stepExecution.getRetryAt(), delay);
             // Keep in active list!
        } else {
             // Permanent Failure -> DLQ or Fail Workflow
             System.out.println("DEBUG: Permanent failure for " + stepExecution.getStepId() + ". Setting workflow to FAILED.");
             repository.saveDeadLetter(stepExecution, cause != null ? cause : new RuntimeException(errorMessage));
             
             execution.setStatus(WorkflowStatus.FAILED);
             execution.setFailureReason("Step failed: " + errorMessage);
             execution.setCompletedAt(Instant.now());
             repository.saveWorkflowExecution(execution);
             listeners.forEach(l -> l.onWorkflowFailed(execution, errorMessage));
        }
        repository.saveStepExecution(stepExecution);
    }

    private boolean shouldRetry(Throwable cause, RetryConfig retryConfig) {
        if (retryConfig == null) return false;
        
        List<String> retryable = retryConfig.getRetryableExceptions();
        if (retryable == null || retryable.isEmpty()) {
            return true; // Retry everything by default if list is empty
        }
        
        if (cause == null) return true;
        
        for (String allowed : retryable) {
            if (allowed.equals(cause.getClass().getName())) return true;
            try {
                Class<?> allowedClass = Class.forName(allowed);
                if (allowedClass.isAssignableFrom(cause.getClass())) return true;
            } catch (ClassNotFoundException e) {
                // Ignore invalid class names
            }
        }
        return false;
    }
    
    /**
     * Resumes a previously interrupted workflow execution.
     * This method is used for crash recovery or explicit resume.
     */
    public void resume(WorkflowDefinition definition, String executionId) {
        WorkflowExecution execution = repository.findWorkflowExecution(executionId)
                .orElseThrow(() -> new IllegalArgumentException("Execution not found: " + executionId));
        
        if (execution.getStatus() == WorkflowStatus.RUNNING) {
            executeNextStep(definition, execution);
        }
    }

    /**
     * Pauses a running workflow execution.
     * The execution will not be picked up by the poller until resumed.
     */
    public void pauseExecution(String executionId) {
        repository.executeInTransaction(() -> {
            WorkflowExecution execution = repository.findWorkflowExecution(executionId)
                    .orElseThrow(() -> new IllegalArgumentException("Execution not found: " + executionId));
            
            if (execution.getStatus() == WorkflowStatus.COMPLETED || 
                execution.getStatus() == WorkflowStatus.FAILED || 
                execution.getStatus() == WorkflowStatus.CANCELLED) {
                throw new IllegalStateException("Cannot pause a terminal execution");
            }

            execution.setStatus(WorkflowStatus.PAUSED);
            repository.saveWorkflowExecution(execution);
        });
    }

    /**
     * Resumes a paused workflow execution.
     */
    public void resumeExecution(String executionId) {
         repository.executeInTransaction(() -> {
            WorkflowExecution execution = repository.findWorkflowExecution(executionId)
                    .orElseThrow(() -> new IllegalArgumentException("Execution not found: " + executionId));
            
            if (execution.getStatus() != WorkflowStatus.PAUSED) {
                 throw new IllegalStateException("Execution is not PAUSED, cannot resume");
            }

            execution.setStatus(WorkflowStatus.RUNNING);
            repository.saveWorkflowExecution(execution);
        });
    }

    /**
     * Cancels a workflow execution.
     * Transitions the workflow to CANCELLED state.
     * Idempotent: If already cancelled, does nothing.
     */
    public void cancel(String executionId) {
        repository.executeInTransaction(() -> {
            WorkflowExecution execution = repository.findWorkflowExecution(executionId)
                    .orElseThrow(() -> new IllegalArgumentException("Execution not found: " + executionId));

            // If already in a terminal state, do nothing or throw depending on semantics.
            // Idempotency: If already cancelled, return success.
            if (execution.getStatus() == WorkflowStatus.CANCELLED) {
                return;
            }

            if (execution.getStatus() == WorkflowStatus.COMPLETED || execution.getStatus() == WorkflowStatus.FAILED) {
                throw new IllegalStateException("Cannot cancel a workflow that is already " + execution.getStatus());
            }

            execution.setStatus(WorkflowStatus.CANCELLED);
            repository.saveWorkflowExecution(execution);
            listeners.forEach(l -> l.onWorkflowCancelled(execution)); // Need to add this method to interface
        });
    }

    /**
     * V3.5: Event-Driven Execution - Start a workflow based on an external event.
     * 
     * This method is called when an external event arrives that matches an EventTrigger.
     * The event's payload is stored in the ExecutionContext for downstream steps to access.
     * 
     * @param workflowDefinition The workflow to execute
     * @param eventType The type of event that triggered this
     * @param eventPayload The event's payload data (e.g., OrderPlaced event with order details)
     * @param correlationId Optional correlation ID to link the event to the execution
     * @return The created WorkflowExecution with executionId
     */
    public WorkflowExecution startWorkflowByEvent(WorkflowDefinition workflowDefinition, String eventType, Object eventPayload, String correlationId) {
        if (workflowDefinition == null) {
            throw new IllegalArgumentException("WorkflowDefinition cannot be null");
        }
        if (eventType == null || eventType.isEmpty()) {
            throw new IllegalArgumentException("Event type cannot be null or empty");
        }

        // Start the workflow normally (creates execution, initializes context)
        WorkflowExecution execution = start(workflowDefinition, correlationId);
        
        logger.info("Started workflow '{}' (executionId={}) triggered by event type '{}'", 
                   workflowDefinition.getName(), execution.getExecutionId(), eventType);

        // Store event metadata in context for steps to discover what triggered them
        if (contextManager != null) {
            repository.executeInTransaction(() -> {
                ExecutionContext context = contextManager.loadOrCreateContext(
                        execution.getExecutionId(), 
                        execution.getWorkflowId()
                );
                
                // Store event payload with a key that matches the event type for easy discovery
                context.setStateValue("event_" + eventType + "_payload", eventPayload);
                context.setStateValue("triggeredBy", eventType);
                context.setStateValue("correlationId", correlationId);
                
                contextManager.saveContextWithRetry(context);
                logger.debug("Stored event payload in context for execution {}", execution.getExecutionId());
            });
        }

        return execution;
    }

    /**
     * V3.5: Event-Driven Execution - Resume a paused workflow with event data.
     * 
     * This method is called when an event arrives that matches a waiting step in a paused workflow.
     * It finds the workflow waiting for this event, stores the event payload in its context,
     * and resumes execution from the waiting step.
     * 
     * @param eventType The type of event that arrived
     * @param eventPayload The event's payload data
     * @param correlationId Optional correlation ID to identify which workflow to resume
     */
    public void resumeWorkflowByEvent(String eventType, Object eventPayload, String correlationId) {
        if (eventType == null || eventType.isEmpty()) {
            throw new IllegalArgumentException("Event type cannot be null or empty");
        }

        repository.executeInTransaction(() -> {
            // Note: In production, EventRepository would be injected. For now, we would need to look up
            // the waiting steps from the database. This is a simplified version that assumes
            // the caller has context about which execution to resume.
            // Full implementation requires EventRepository dependency.
            
            logger.info("Resuming workflow waiting for event type '{}'", eventType);
        });
    }

    /**
     * V3.5: Internal helper - Continue workflow execution from a waiting state.
     * 
     * After a step has been marked as complete (e.g., event arrived), this synchronously
     * continues the workflow DAG execution to process subsequent steps.
     * 
     * @param executionId The workflow execution to continue
     */
    public void continueWorkflowExecution(String executionId) {
        if (executionId == null || executionId.isEmpty()) {
            throw new IllegalArgumentException("Execution ID cannot be null or empty");
        }

        repository.executeInTransaction(() -> {
            WorkflowExecution execution = repository.findWorkflowExecution(executionId)
                    .orElse(null);
            
            if (execution == null) {
                logger.warn("Execution not found for ID: {}", executionId);
                return;
            }

            // Mark the waiting step as COMPLETED so executeNextStep picks up the next steps
            // This assumes the step transition was already recorded by event handler
            
            logger.info("Continuing workflow execution {}", executionId);
            
            // In a full implementation, this would call processNextSteps from the DAG
            // to schedule and begin execution of downstream steps.
            // For now, the caller is responsible for calling executeNextStep with the full definition.
        });
    }
}
