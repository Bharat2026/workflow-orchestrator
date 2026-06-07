package com.bharatkrishna.workfloworchestrator.infrastructure.observability;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests for EventMetrics
 */
public class EventMetricsTest {

    private EventMetrics metrics;

    @BeforeEach
    public void setUp() {
        metrics = new EventMetrics();
    }

    @Test
    public void testRecordEventReceived() {
        metrics.recordEventReceived("ORDER_CONFIRMED");
        
        assertEquals(1, metrics.getSnapshot().getTotalEventsReceived());
    }

    @Test
    public void testRecordEventProcessed() {
        metrics.recordEventReceived("ORDER_CONFIRMED");
        metrics.recordEventProcessed("ORDER_CONFIRMED");
        
        assertEquals(1, metrics.getSnapshot().getTotalEventsProcessed());
    }

    @Test
    public void testMultipleEvents() {
        metrics.recordEventReceived("ORDER_CONFIRMED");
        metrics.recordEventReceived("PAYMENT_RECEIVED");
        metrics.recordEventReceived("ORDER_CONFIRMED");
        
        assertEquals(3, metrics.getSnapshot().getTotalEventsReceived());
    }

    @Test
    public void testRoutingDecision() {
        metrics.recordRoutingDecision("ORDER_CONFIRMED", 3, 15);
        
        MetricsSnapshot snapshot = metrics.getSnapshot();
        assertEquals(1, snapshot.getTotalRoutingDecisions());
        assertEquals(3, snapshot.getTotalTriggersMatched());
        assertEquals(15, snapshot.getAverageRoutingTimeMs());
    }

    @Test
    public void testSuccessRate() {
        metrics.recordEventReceived("ORDER_CONFIRMED");
        metrics.recordEventReceived("ORDER_CONFIRMED");
        metrics.recordEventProcessed("ORDER_CONFIRMED");
        
        MetricsSnapshot snapshot = metrics.getSnapshot();
        assertEquals(50.0, snapshot.getSuccessRate());
    }

    @Test
    public void testWorkflowTriggered() {
        metrics.recordWorkflowTriggered("payment-workflow");
        metrics.recordWorkflowTriggered("payment-workflow");
        metrics.recordWorkflowTriggered("notification-workflow");
        
        var distribution = metrics.getWorkflowTriggerDistribution();
        assertEquals(2L, distribution.get("payment-workflow"));
        assertEquals(1L, distribution.get("notification-workflow"));
    }

    @Test
    public void testTimeoutExpired() {
        metrics.recordTimeoutExpired("exec-123");
        metrics.recordTimeoutExpired("exec-124");
        
        assertEquals(2, metrics.getSnapshot().getTotalTimeoutExpired());
    }

    @Test
    public void testReset() {
        metrics.recordEventReceived("ORDER_CONFIRMED");
        assertEquals(1, metrics.getSnapshot().getTotalEventsReceived());
        
        metrics.reset();
        assertEquals(0, metrics.getSnapshot().getTotalEventsReceived());
    }

    @Test
    public void testEventTypeDistribution() {
        metrics.recordEventReceived("ORDER_CONFIRMED");
        metrics.recordEventReceived("PAYMENT_RECEIVED");
        metrics.recordEventReceived("ORDER_CONFIRMED");
        
        var distribution = metrics.getEventTypeDistribution();
        assertEquals(2L, distribution.get("ORDER_CONFIRMED"));
        assertEquals(1L, distribution.get("PAYMENT_RECEIVED"));
    }

    @Test
    public void testAverageTriggersPerEvent() {
        metrics.recordRoutingDecision("ORDER_CONFIRMED", 2, 10);
        metrics.recordRoutingDecision("PAYMENT_RECEIVED", 3, 12);
        
        MetricsSnapshot snapshot = metrics.getSnapshot();
        assertEquals(2.5, snapshot.getAverageTriggersPerEvent());
    }

    @Test
    public void testFailureRate() {
        metrics.recordEventReceived("ORDER_CONFIRMED");
        metrics.recordEventReceived("ORDER_CONFIRMED");
        metrics.recordEventReceived("ORDER_CONFIRMED");
        metrics.recordEventFailed("ORDER_CONFIRMED", "timeout");
        
        MetricsSnapshot snapshot = metrics.getSnapshot();
        assertEquals(33.33, snapshot.getFailureRate(), 0.1);
    }
}
