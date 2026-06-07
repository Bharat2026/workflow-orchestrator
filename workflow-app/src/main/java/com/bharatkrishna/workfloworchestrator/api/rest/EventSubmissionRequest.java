package com.bharatkrishna.workfloworchestrator.api.rest;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;
import java.util.Map;

/**
 * Request to submit a single event
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class EventSubmissionRequest {
    
    /** Event type (e.g., "ORDER_CONFIRMED") - REQUIRED */
    private String type;
    
    /** Event payload - optional */
    private Map<String, Object> payload;
    
    /** Source system that originated event */
    private String source;
    
    /** Correlation ID for request tracking */
    private String correlationId;
}
