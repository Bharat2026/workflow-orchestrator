package com.bharatkrishna.workfloworchestrator.infrastructure.observability;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;

import java.time.Instant;
import java.util.List;

/**
 * Single audit trail entry for event-driven workflow execution
 */
@Data
@Builder
@AllArgsConstructor
public class AuditEntry {
    
    private Instant timestamp;
    
    // Event-related fields
    private String eventId;
    private String eventType;              // The audit entry type (EVENT_RECEIVED, ROUTING_DECISION, etc.)
    private String eventPayloadType;       // The event payload type (e.g., "ORDER_CONFIRMED")
    private String source;
    private String correlationId;
    
    // Workflow/Execution related fields
    private String executionId;
    private String workflowId;
    private String stepId;
    
    // Routing related fields
    private List<String> targetWorkflows;
    
    // Details
    private String details;
    private String errorMessage;
    
    /**
     * Get human-readable entry
     */
    @Override
    public String toString() {
        return String.format(
            "[%s] %s - Event: %s, Execution: %s, Details: %s",
            timestamp, eventType, eventId, executionId, details
        );
    }
}
