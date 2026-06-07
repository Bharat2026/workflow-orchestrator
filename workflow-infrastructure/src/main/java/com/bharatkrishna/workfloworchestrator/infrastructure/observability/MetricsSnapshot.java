package com.bharatkrishna.workfloworchestrator.infrastructure.observability;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;

/**
 * Immutable snapshot of event metrics at a point in time
 */
@Data
@Builder
@AllArgsConstructor
public class MetricsSnapshot {
    
    private long totalEventsReceived;
    private long totalEventsProcessed;
    private long totalEventsFailed;
    private long totalRoutingDecisions;
    private long totalTriggersMatched;
    private long totalTimeoutExpired;
    private long averageRoutingTimeMs;
    private long maxRoutingTimeMs;
    private double successRate;
    
    /**
     * Calculate event processing rate (events per decision)
     */
    public double getAverageTriggersPerEvent() {
        if (totalRoutingDecisions == 0) return 0;
        return (double) totalTriggersMatched / totalRoutingDecisions;
    }
    
    /**
     * Calculate failure rate percentage
     */
    public double getFailureRate() {
        if (totalEventsReceived == 0) return 0;
        return (totalEventsFailed * 100.0) / totalEventsReceived;
    }
    
    /**
     * Get human-readable summary
     */
    @Override
    public String toString() {
        return String.format(
            "EventMetrics{events=%d, processed=%d (%.1f%%), routing_decisions=%d, " +
            "avg_time=%dms, max_time=%dms, triggers_matched=%d, timeouts=%d}",
            totalEventsReceived, totalEventsProcessed, successRate,
            totalRoutingDecisions, averageRoutingTimeMs, maxRoutingTimeMs,
            totalTriggersMatched, totalTimeoutExpired
        );
    }
}
