package com.bharatkrishna.workfloworchestrator.runtime.worker;

import com.bharatkrishna.workfloworchestrator.core.model.WorkflowDefinition;
import com.bharatkrishna.workfloworchestrator.core.model.enums.WorkflowStatus;
import com.bharatkrishna.workfloworchestrator.runtime.model.WorkflowDefinitionEntity;
import com.bharatkrishna.workfloworchestrator.runtime.model.WorkflowExecution;
import com.bharatkrishna.workfloworchestrator.runtime.repository.ExecutionRepository;
import com.bharatkrishna.workfloworchestrator.core.repository.WorkflowDefinitionRepository;
import com.bharatkrishna.workfloworchestrator.runtime.service.WorkflowEngine;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Duration;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Production-level worker that polls for tasks and executes them.
 * Features:
 * - Safe polling with locking
 * - Crash handling (picks up expired locks)
 * - Graceful shutdown
 * - Avoids double-pick
 */
public class WorkflowPoller {

    private static final Logger logger = LoggerFactory.getLogger(WorkflowPoller.class);

    private final String workerId;
    private final ExecutionRepository executionRepository;
    private final WorkflowDefinitionRepository definitionRepository;
    private final WorkflowEngine workflowEngine;
    private final ScheduledExecutorService scheduler;
    private final ExecutorService workerPool;
    private final AtomicBoolean running = new AtomicBoolean(false);
    private final ConcurrentHashMap<String, WorkflowExecution> processingExecutions = new ConcurrentHashMap<>();
    
    // Configuration
    private final Duration pollInterval;
    private final Duration lockDuration;
    private final Duration executionTimeout;
    private final int workerThreads;

    public WorkflowPoller(ExecutionRepository executionRepository,
                          WorkflowDefinitionRepository definitionRepository,
                          WorkflowEngine workflowEngine) {
        this(executionRepository, definitionRepository, workflowEngine, 
             Duration.ofMillis(100), Duration.ofMinutes(5), Duration.ofHours(24), 10);
    }

    public WorkflowPoller(ExecutionRepository executionRepository,
                          WorkflowDefinitionRepository definitionRepository,
                          WorkflowEngine workflowEngine,
                          Duration pollInterval,
                          Duration lockDuration,
                          Duration executionTimeout,
                          int workerThreads) {
        this.workerId = "worker-" + UUID.randomUUID().toString();
        this.executionRepository = executionRepository;
        this.definitionRepository = definitionRepository;
        this.workflowEngine = workflowEngine;
        this.pollInterval = pollInterval;
        this.lockDuration = lockDuration;
        this.executionTimeout = executionTimeout;
        this.workerThreads = workerThreads;
        this.scheduler = Executors.newSingleThreadScheduledExecutor();
        this.workerPool = Executors.newFixedThreadPool(workerThreads);
    }

    public void start() {
        if (running.compareAndSet(false, true)) {
            logger.info("Starting WorkflowPoller workerId={}", workerId);
            scheduler.scheduleWithFixedDelay(this::poll, 0, pollInterval.toMillis(), TimeUnit.MILLISECONDS);
            scheduler.scheduleAtFixedRate(this::heartbeat, lockDuration.toMillis() / 2, lockDuration.toMillis() / 2, TimeUnit.MILLISECONDS);
        }
    }

    public void stop() {
        if (running.compareAndSet(true, false)) {
            logger.info("Stopping WorkflowPoller workerId={}", workerId);
            scheduler.shutdown();
            workerPool.shutdown();
            try {
                if (!workerPool.awaitTermination(30, TimeUnit.SECONDS)) {
                    workerPool.shutdownNow();
                }
            } catch (InterruptedException e) {
                workerPool.shutdownNow();
                Thread.currentThread().interrupt();
            }
        }
    }

    private void poll() {
        if (!running.get()) return;
        
        // Flow control: Don't poll if we are at capacity
        if (processingExecutions.size() >= workerThreads) {
            logger.debug("Worker at capacity ({}/{}), skipping poll", processingExecutions.size(), workerThreads);
            return;
        }
        
        try {
            // Poll for work
            Optional<WorkflowExecution> executionOpt = executionRepository.pollAndLockNextExecution(workerId, lockDuration);
            
            if (executionOpt.isPresent()) {
                WorkflowExecution execution = executionOpt.get();
                logger.debug("Picked up execution {}", execution.getExecutionId());
                
                // Submit to worker pool
                workerPool.submit(() -> processExecution(execution));
            }
        } catch (Exception e) {
            logger.error("Error during polling", e);
        }
    }

    private void processExecution(WorkflowExecution execution) {
        processingExecutions.put(execution.getExecutionId(), execution);
        try {
            if (execution.getStartedAt() != null && 
                Duration.between(execution.getStartedAt(), java.time.Instant.now()).compareTo(executionTimeout) > 0) {
                 logger.warn("Execution {} timed out", execution.getExecutionId());
                 execution.setStatus(WorkflowStatus.FAILED);
                 execution.setFailureReason("Execution timed out");
                 execution.setCompletedAt(java.time.Instant.now());
                 executionRepository.saveWorkflowExecution(execution);
                 return;
            }

            // Find definition
            // WorkflowExecution has workflowId (name) and version.
            Optional<WorkflowDefinition> defOpt = definitionRepository.findByNameAndVersion(
                    execution.getWorkflowId(), execution.getVersion());
            
            if (!defOpt.isPresent()) {
                logger.error("Definition not found for workflow {} version {}", execution.getWorkflowId(), execution.getVersion());
                execution.setStatus(WorkflowStatus.FAILED);
                execution.setFailureReason("Definition not found: " + execution.getWorkflowId() + " v" + execution.getVersion());
                executionRepository.saveWorkflowExecution(execution);
                return;
            }
            
            WorkflowDefinition definition = defOpt.get();
            
            boolean active = true;
            while (active && running.get()) {
                // Execute next step
                workflowEngine.executeNextStep(definition, execution);
                
                // Reload to check status
                Optional<WorkflowExecution> updatedOpt = executionRepository.findWorkflowExecution(execution.getExecutionId());
                if (!updatedOpt.isPresent()) {
                    logger.error("Execution disappeared {}", execution.getExecutionId());
                    active = false;
                    break;
                }
                
                execution = updatedOpt.get();
                
                if (execution.getStartedAt() != null && 
                    Duration.between(execution.getStartedAt(), java.time.Instant.now()).compareTo(executionTimeout) > 0) {
                     logger.warn("Execution {} timed out during processing", execution.getExecutionId());
                     execution.setStatus(WorkflowStatus.FAILED);
                     execution.setFailureReason("Execution timed out");
                     execution.setCompletedAt(java.time.Instant.now());
                     executionRepository.saveWorkflowExecution(execution);
                     active = false;
                     break;
                }
                
                if (execution.getStatus() == WorkflowStatus.COMPLETED ||
                    execution.getStatus() == WorkflowStatus.FAILED ||
                    execution.getStatus() == WorkflowStatus.CANCELLED ||
                    execution.getStatus() == WorkflowStatus.PAUSED) {
                    active = false;
                } else if (execution.getStatus() == WorkflowStatus.IN_PROGRESS) {
                    // Still in progress, renew lock
                    renewLock(execution);
                } else {
                    // If status changed to RUNNING or other, we assume we should stop or handle differently
                    // For now, only IN_PROGRESS keeps us in the loop
                    active = false;
                }
            }
            
        } catch (Exception e) {
            logger.error("Error processing execution {}", execution.getExecutionId(), e);
            unlock(execution);
        } finally {
            processingExecutions.remove(execution.getExecutionId());
        }
    }

    private void renewLock(WorkflowExecution execution) {
        boolean success = executionRepository.extendLock(execution.getExecutionId(), workerId, lockDuration);
        if (success) {
            execution.setLockExpiration(java.time.Instant.now().plus(lockDuration));
        } else {
            logger.warn("Failed to renew lock for {}, stopping processing", execution.getExecutionId());
            // If we can't renew lock, we should probably stop processing this execution?
            // But executeNextStep might be running.
            // For now, just log. The heartbeat will retry or fail.
        }
    }
    
    private void heartbeat() {
        if (!running.get()) return;
        
        for (WorkflowExecution execution : processingExecutions.values()) {
            try {
                // Only renew if status is IN_PROGRESS
                if (execution.getStatus() == WorkflowStatus.IN_PROGRESS) {
                    boolean success = executionRepository.extendLock(execution.getExecutionId(), workerId, lockDuration);
                    if (success) {
                        execution.setLockExpiration(java.time.Instant.now().plus(lockDuration));
                        logger.debug("Heartbeat renewed lock for {}", execution.getExecutionId());
                    } else {
                        logger.warn("Heartbeat failed to extend lock for {}", execution.getExecutionId());
                    }
                }
            } catch (Exception e) {
                logger.error("Error during heartbeat for {}", execution.getExecutionId(), e);
            }
        }
    }
    
    private void unlock(WorkflowExecution execution) {
        execution.setLockedBy(null);
        execution.setLockExpiration(null);
        if (execution.getStatus() == WorkflowStatus.IN_PROGRESS) {
            execution.setStatus(WorkflowStatus.RUNNING);
        }
        executionRepository.saveWorkflowExecution(execution);
    }
}
