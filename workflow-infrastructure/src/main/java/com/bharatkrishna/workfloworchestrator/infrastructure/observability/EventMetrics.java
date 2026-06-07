package com.bharatkrishna.workfloworchestrator.infrastructure.observability;

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Metrics collector for event-driven workflow execution
 * Tracks routing decisions, processing times, and failure rates
 */
public class EventMetrics {
    
    private final AtomicLong totalEventsReceived = new AtomicLong(0);
    private final AtomicLong totalEventsProcessed = new AtomicLong(0);
    private final AtomicLong totalEventsFailed = new AtomicLong(0);
    private final AtomicLong totalRoutingDecisions = new AtomicLong(0);
    private final AtomicLong totalTriggersMatched = new AtomicLong(0);
    private final AtomicLong totalTimeoutExpired = new AtomicLong(0);
    
    private final ConcurrentHashMap<String, AtomicLong> eventTypeCounters = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, AtomicLong> workflowTriggerCounters = new ConcurrentHashMap<>();
    
    // Timing metrics
    private final ConcurrentHashMap<String, Long> routingTimes = new ConcurrentHashMap<>();
    private final AtomicLong totalRoutingTimeMs = new AtomicLong(0);
    private final AtomicLong maxRoutingTimeMs = new AtomicLong(0);

    /**
     * Record receipt of a new event
     */
    public void recordEventReceived(String eventType) {
        totalEventsReceived.incrementAndGet();
        eventTypeCounters.computeIfAbsent(eventType, k -> new AtomicLong(0)).incrementAndGet();
    }

    /**
     * Record successful event processing
     */
    public void recordEventProcessed(String eventType) {
        totalEventsProcessed.incrementAndGet();
    }

    /**
     * Record failed event processing
     */
    public void recordEventFailed(String eventType, String reason) {
        totalEventsFailed.incrementAndGet();
    }

    /**
     * Record a routing decision
     * @param eventType The event type
     * @param matchedWorkflows Number of workflows matched
     * @param routingTimeMs Time taken for routing decision
     */
    public void recordRoutingDecision(String eventType, int matchedWorkflows, long routingTimeMs) {
        totalRoutingDecisions.incrementAndGet();
        totalTriggersMatched.addAndGet(matchedWorkflows);
        totalRoutingTimeMs.addAndGet(routingTimeMs);
        
        if (routingTimeMs > maxRoutingTimeMs.get()) {
            maxRoutingTimeMs.set(routingTimeMs);
        }
    }

    /**
     * Record a workflow being triggered
     */
    public void recordWorkflowTriggered(String workflowDefinitionId) {
        workflowTriggerCounters
            .computeIfAbsent(workflowDefinitionId, k -> new AtomicLong(0))
            .incrementAndGet();
    }

    /**
     * Record timeout expiration
     */
    public void recordTimeoutExpired(String executionId) {
        totalTimeoutExpired.incrementAndGet();
    }

    /**
     * Get snapshot of all metrics
     */
    public MetricsSnapshot getSnapshot() {
        return MetricsSnapshot.builder()
            .totalEventsReceived(totalEventsReceived.get())
            .totalEventsProcessed(totalEventsProcessed.get())
            .totalEventsFailed(totalEventsFailed.get())
            .totalRoutingDecisions(totalRoutingDecisions.get())
            .totalTriggersMatched(totalTriggersMatched.get())
            .totalTimeoutExpired(totalTimeoutExpired.get())
            .averageRoutingTimeMs(
                totalRoutingDecisions.get() > 0 
                    ? totalRoutingTimeMs.get() / totalRoutingDecisions.get()
                    : 0
            )
            .maxRoutingTimeMs(maxRoutingTimeMs.get())
            .successRate(calculateSuccessRate())
            .build();
    }

    /**
     * Get event type distribution
     */
    public ConcurrentHashMap<String, Long> getEventTypeDistribution() {
        ConcurrentHashMap<String, Long> result = new ConcurrentHashMap<>();
        eventTypeCounters.forEach((key, value) -> result.put(key, value.get()));
        return result;
    }

    /**
     * Get workflow trigger distribution
     */
    public ConcurrentHashMap<String, Long> getWorkflowTriggerDistribution() {
        ConcurrentHashMap<String, Long> result = new ConcurrentHashMap<>();
        workflowTriggerCounters.forEach((key, value) -> result.put(key, value.get()));
        return result;
    }

    /**
     * Reset all metrics (useful for testing)
     */
    public void reset() {
        totalEventsReceived.set(0);
        totalEventsProcessed.set(0);
        totalEventsFailed.set(0);
        totalRoutingDecisions.set(0);
        totalTriggersMatched.set(0);
        totalTimeoutExpired.set(0);
        totalRoutingTimeMs.set(0);
        maxRoutingTimeMs.set(0);
        eventTypeCounters.clear();
        workflowTriggerCounters.clear();
    }

    private double calculateSuccessRate() {
        long received = totalEventsReceived.get();
        if (received == 0) return 100.0;
        
        long processed = totalEventsProcessed.get();
        return (processed * 100.0) / received;
    }
}
