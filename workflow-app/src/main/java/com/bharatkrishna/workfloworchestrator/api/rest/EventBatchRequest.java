package com.bharatkrishna.workfloworchestrator.api.rest;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * Request to submit multiple events in a single batch
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class EventBatchRequest {
    
    /** List of events to submit */
    private List<EventSubmissionRequest> events;
}
