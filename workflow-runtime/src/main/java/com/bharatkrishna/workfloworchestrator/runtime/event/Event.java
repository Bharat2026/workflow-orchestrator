package com.bharatkrishna.workfloworchestrator.runtime.event;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

/**
 * Represents an external event that can trigger or resume workflows.
 * 
 * Events are immutable once created and provide complete audit trail
 * for workflow execution based on external signals.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Event {
    
    /** Unique UUID identifier */
    private String id;
    
    /** Event type (e.g., "OrderPlaced", "PaymentReceived") */
    private String type;
    
    /** Event payload - JSON serializable object */
    private Object payload;
    
    /** Correlation ID to link to execution or tenant */
    private String correlationId;
    
    /** Which execution was triggered by this event */
    private String executionId;
    
    /** When the event occurred */
    private Instant timestamp;
    
    /** External system that emitted this event */
    private String source;
    
    /** Current status of the event */
    private EventStatus status;
    
    /** When the event was processed */
    private Instant processedAt;
    
    /** Error message if status is FAILED */
    private String errorMessage;
}
