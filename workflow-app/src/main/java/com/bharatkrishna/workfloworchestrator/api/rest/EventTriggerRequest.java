package com.bharatkrishna.workfloworchestrator.api.rest;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.Map;

/**
 * Request to create or update an event trigger
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class EventTriggerRequest {
    
    /** Event type that triggers this workflow */
    private String eventType;
    
    /** Workflow definition ID to trigger */
    private String workflowDefinitionId;
    
    /** Filter criteria for event matching */
    private Map<String, Object> filters;
}
