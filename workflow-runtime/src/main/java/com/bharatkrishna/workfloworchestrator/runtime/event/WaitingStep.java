package com.bharatkrishna.workfloworchestrator.runtime.event;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

/**
 * WaitingStep: Track workflow steps paused waiting for external events.
 * 
 * When a step handler marks itself as WAITING for an event, a WaitingStep
 * record is created to track the pause and enable timeout handling.
 * 
 * When the event arrives, the WaitingStep is updated/removed and the
 * workflow resumes execution from that step.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class WaitingStep {
    
    /** Unique identifier */
    private Long id;
    
    /** The workflow execution that is waiting */
    private Long executionId;
    
    /** The step ID that is in the waiting state */
    private String stepId;
    
    /** The event type being waited for */
    private String eventType;
    
    /** When the wait expires (for timeout handling) */
    private Instant timeoutAt;
    
    /** When this wait record was created */
    private Instant createdAt;
}
