package com.bharatkrishna.workfloworchestrator.runtime.event;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.Map;

/**
 * EventTrigger: Routing configuration for events to workflows.
 * 
 * An EventTrigger defines which workflow should be started when a specific
 * event type arrives. It can include optional filters to match only events
 * with certain payload characteristics.
 * 
 * Example: EventTrigger for "OrderPlaced" events
 *  - eventType: "OrderPlaced"
 *  - workflowDefinitionId: "order-processing-workflow"
 *  - filters: {"region": "US", "total": ">100"}
 * 
 * This allows different workflows to handle the same event type based on
 * event content, enabling sophisticated event routing strategies.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class EventTrigger {
    
    /** Unique identifier */
    private Long id;
    
    /** The event type that triggers this rule (e.g., "OrderPlaced", "PaymentReceived") */
    private String eventType;
    
    /** The workflow definition ID to execute when this event arrives */
    private String workflowDefinitionId;
    
    /** Optional filters on event payload (e.g., region="US", amount>100) */
    private Map<String, Object> filters;
    
    /** Whether this trigger is currently active */
    private boolean active;
    
    /** When this trigger was created */
    private Instant createdAt;
    
    /** Who created this trigger */
    private String createdBy;
    
    /**
     * Check if an event payload matches the filters defined in this trigger.
     * 
     * Uses simple equality matching: each filter key must match the event payload value.
     * 
     * @param payload The event payload to match against filters
     * @return true if payload matches all filters (or no filters defined)
     */
    public boolean matchesFilters(Map<String, Object> payload) {
        if (filters == null || filters.isEmpty()) {
            return true; // No filters = match all events
        }
        
        if (payload == null) {
            return false; // Can't match if no payload to check
        }
        
        // All filters must match
        for (Map.Entry<String, Object> filter : filters.entrySet()) {
            Object payloadValue = payload.get(filter.getKey());
            if (payloadValue == null || !payloadValue.equals(filter.getValue())) {
                return false;
            }
        }
        
        return true;
    }
}
