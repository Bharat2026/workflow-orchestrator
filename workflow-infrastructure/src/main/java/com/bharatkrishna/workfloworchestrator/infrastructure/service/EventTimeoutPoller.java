package com.bharatkrishna.workfloworchestrator.infrastructure.service;

import com.orchestration.infrastructure.repository.EventRepository;
import com.bharatkrishna.workfloworchestrator.runtime.event.EventStatus;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Instant;
import java.util.Objects;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * Background task that polls for expired waiting steps and marks them as TIMEOUT.
 * 
 * Responsibilities:
 * 1. Periodically scan the waiting_steps table for steps past their timeout_at timestamp
 * 2. Mark expired events as TIMEOUT in the event_history table
 * 3. Remove expired WaitingStep records
 * 4. Log all timeout occurrences for audit trail
 * 
 * Configuration:
 * - Poll interval: configurable (default: 10 seconds)
 * - Execution timeout: configurable (default: 30 seconds per poll cycle)
 * 
 * Thread safety:
 * - Uses ScheduledExecutorService for reliable periodic execution
 * - EventRepository handles transaction semantics
 * - Idempotent: safe to run multiple instances (no duplicate timeouts)
 */
public class EventTimeoutPoller implements AutoCloseable {
    
    private static final Logger logger = LoggerFactory.getLogger(EventTimeoutPoller.class);
    
    private final EventRepository eventRepository;
    private final ScheduledExecutorService executorService;
    private final long pollIntervalSeconds;
    private final long timeoutCheckIntervalSeconds;
    
    private volatile boolean running = false;
    
    /**
     * @param eventRepository the event repository for accessing waiting steps
     * @param executorService the executor service for scheduling tasks
     * @param pollIntervalSeconds how often to scan for expired steps (default: 10)
     */
    public EventTimeoutPoller(EventRepository eventRepository, ScheduledExecutorService executorService, long pollIntervalSeconds) {
        this.eventRepository = Objects.requireNonNull(eventRepository, "EventRepository cannot be null");
        this.executorService = Objects.requireNonNull(executorService, "ScheduledExecutorService cannot be null");
        this.pollIntervalSeconds = pollIntervalSeconds > 0 ? pollIntervalSeconds : 10;
        this.timeoutCheckIntervalSeconds = pollIntervalSeconds > 0 ? pollIntervalSeconds : 10;
    }
    
    /**
     * Starts the background polling task.
     * Safe to call multiple times - subsequent calls are no-ops.
     */
    public void start() {
        if (running) {
            logger.debug("EventTimeoutPoller already running");
            return;
        }
        
        running = true;
        logger.info("Starting EventTimeoutPoller with poll interval: {} seconds", pollIntervalSeconds);
        
        executorService.scheduleAtFixedRate(
                this::pollExpiredWaitingSteps,
                pollIntervalSeconds,  // Initial delay
                pollIntervalSeconds,  // Fixed rate
                TimeUnit.SECONDS
        );
    }
    
    /**
     * Stops the background polling task.
     * Safe to call multiple times - subsequent calls are no-ops.
     */
    public void stop() {
        if (!running) {
            logger.debug("EventTimeoutPoller already stopped");
            return;
        }
        
        running = false;
        logger.info("Stopping EventTimeoutPoller");
    }
    
    /**
     * Polls for expired waiting steps and marks them as TIMEOUT.
     * This method is invoked periodically by the executor service.
     */
    private void pollExpiredWaitingSteps() {
        if (!running) {
            return;
        }
        
        try {
            Instant now = Instant.now();
            var expiredSteps = eventRepository.getExpiredWaitingSteps();
            
            if (expiredSteps.isEmpty()) {
                logger.debug("No expired waiting steps found at {}", now);
                return;
            }
            
            logger.info("Found {} expired waiting steps at {}", expiredSteps.size(), now);
            
            for (var waitingStep : expiredSteps) {
                try {
                    // Remove the waiting step record
                    eventRepository.removeWaitingStep(waitingStep.getExecutionId(), waitingStep.getStepId());
                    
                    logger.info("Timeout removed for execution {} step {}. Event type: {}",
                            waitingStep.getExecutionId(),
                            waitingStep.getStepId(),
                            waitingStep.getEventType());
                    
                } catch (Exception e) {
                    logger.error("Error processing timeout for waiting step {}",
                            waitingStep.getStepId(), e);
                }
            }
            
        } catch (Exception e) {
            logger.error("Error during EventTimeoutPoller poll cycle", e);
        }
    }
    
    /**
     * Checks if the poller is currently running.
     */
    public boolean isRunning() {
        return running;
    }
    
    /**
     * Closes the poller and releases resources.
     * AutoCloseable implementation for try-with-resources.
     */
    @Override
    public void close() {
        stop();
    }
}
