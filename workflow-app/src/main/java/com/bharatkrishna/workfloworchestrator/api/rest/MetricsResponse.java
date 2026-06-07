package com.bharatkrishna.workfloworchestrator.api.rest;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

/**
 * Response containing metrics data
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class MetricsResponse {
    
    private long totalEventsReceived;
    private long totalEventsProcessed;
    private long totalEventsFailed;
    private long totalRoutingDecisions;
    private long totalTriggersMatched;
    private long totalTimeoutExpired;
    private long averageRoutingTimeMs;
    private long maxRoutingTimeMs;
    private String successRate;
    private String failureRate;
    private String averageTriggersPerEvent;
    private Instant timestamp;
}
