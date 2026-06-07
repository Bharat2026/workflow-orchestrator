package com.bharatkrishna.workfloworchestrator.api.rest;

import com.bharatkrishna.workfloworchestrator.runtime.event.EventStatus;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

/**
 * Response containing event details
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class EventResponse {
    
    private String id;
    private String type;
    private String source;
    private String correlationId;
    private Instant timestamp;
    private EventStatus status;
    private String message;
    private String executionId;
}
