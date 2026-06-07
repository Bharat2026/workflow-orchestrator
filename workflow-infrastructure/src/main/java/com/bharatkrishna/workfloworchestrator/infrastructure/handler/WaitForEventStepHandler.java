package com.bharatkrishna.workfloworchestrator.infrastructure.handler;

import com.bharatkrishna.workfloworchestrator.core.context.StepContext;
import com.bharatkrishna.workfloworchestrator.core.context.StepResult;
import com.bharatkrishna.workfloworchestrator.core.executor.StepExecutor;
import com.bharatkrishna.workfloworchestrator.core.model.WorkflowStep;
import com.orchestration.infrastructure.repository.EventRepository;
import com.bharatkrishna.workfloworchestrator.runtime.event.WaitingStep;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;

/**
 * Step handler for "WAIT_FOR_EVENT" steps.
 * 
 * When a workflow reaches a WAIT_FOR_EVENT step, this handler:
 * 1. Extracts the event type to wait for from step configuration
 * 2. Extracts optional timeout duration (in seconds)
 * 3. Creates a WaitingStep record in the database to track the paused step
 * 4. Returns COMPLETED (the registration itself succeeds)
 * 5. The workflow pauses at this step and resumes when:
 *    - The specified event arrives (EventHandler detects and resumes), OR
 *    - The timeout expires (EventTimeoutPoller detects and marks TIMEOUT)
 * 
 * Configuration format in workflow definition:
 * {
 *   "stepId": "wait_payment",
 *   "stepType": "WAIT_FOR_EVENT",
 *   "configuration": {
 *     "eventType": "payment.completed",
 *     "timeoutSeconds": 3600
 *   }
 * }
 */
public class WaitForEventStepHandler implements StepExecutor {
    
    private static final Logger logger = LoggerFactory.getLogger(WaitForEventStepHandler.class);
    
    private final EventRepository eventRepository;
    private static final String CONFIG_EVENT_TYPE = "eventType";
    private static final String CONFIG_TIMEOUT_SECONDS = "timeoutSeconds";
    
    public WaitForEventStepHandler(EventRepository eventRepository) {
        this.eventRepository = Objects.requireNonNull(eventRepository, "EventRepository cannot be null");
    }
    
    @Override
    public StepResult execute(WorkflowStep step, StepContext context, Object executionContext) {
        try {
            // Extract configuration
            Map<String, Object> config = step.getConfig();
            if (config == null || config.isEmpty()) {
                logger.warn("WAIT_FOR_EVENT step {} has no configuration", step.getStepId());
                return StepResult.failure("Missing event configuration: eventType and timeoutSeconds required");
            }
            
            String eventType = (String) config.get(CONFIG_EVENT_TYPE);
            if (eventType == null || eventType.trim().isEmpty()) {
                logger.warn("WAIT_FOR_EVENT step {} missing eventType configuration", step.getStepId());
                return StepResult.failure("Missing required configuration: eventType");
            }
            
            // Optional timeout (default: 1 hour if not specified)
            long timeoutSeconds = 3600; // 1 hour default
            Object timeoutObj = config.get(CONFIG_TIMEOUT_SECONDS);
            if (timeoutObj != null) {
                if (timeoutObj instanceof Double) {
                    timeoutSeconds = ((Double) timeoutObj).longValue();
                } else if (timeoutObj instanceof Integer) {
                    timeoutSeconds = ((Integer) timeoutObj).longValue();
                } else if (timeoutObj instanceof Long) {
                    timeoutSeconds = (Long) timeoutObj;
                }
            }
            
            // Extract execution ID from ExecutionContext parameter
            if (!(executionContext instanceof com.bharatkrishna.workfloworchestrator.runtime.model.ExecutionContext)) {
                logger.warn("WAIT_FOR_EVENT step {} executed without ExecutionContext", step.getStepId());
                return StepResult.failure("Execution context required for event waiting");
            }
            
            com.bharatkrishna.workfloworchestrator.runtime.model.ExecutionContext execCtx = 
                (com.bharatkrishna.workfloworchestrator.runtime.model.ExecutionContext) executionContext;
            String executionIdStr = execCtx.getExecutionId();
            Long executionId = Long.parseLong(executionIdStr);
            
            String stepId = step.getStepId();
            Instant now = Instant.now();
            Instant timeoutAt = now.plusSeconds(timeoutSeconds);
            
            // Convert timeout to milliseconds for EventRepository API
            long timeoutMs = timeoutSeconds * 1000;
            
            // Save to database using EventRepository interface
            eventRepository.saveWaitingStep(executionId, stepId, eventType, timeoutMs);
            logger.info("Created WaitingStep for execution {} step {} waiting for event type: {}. Timeout: {}",
                    executionId, stepId, eventType, timeoutAt);
            
            // Return success - the wait registration step itself succeeded
            // The actual workflow pause happens when:
            // 1. TransitionResolver sees this is a WAIT_FOR_EVENT step and returns no next step, OR
            // 2. EventHandler detects event arrival and resumes the workflow
            Map<String, Object> output = new HashMap<>();
            output.put("eventType", eventType);
            output.put("timeoutAt", timeoutAt.toString());
            output.put("createdAt", now.toString());
            
            return StepResult.success(output);
            
        } catch (Exception e) {
            logger.error("Error in WaitForEventStepHandler for step {}", step.getStepId(), e);
            return StepResult.failure("Failed to register event wait: " + e.getMessage());
        }
    }
}
