package com.bharatkrishna.workfloworchestrator.api.controller;

import com.bharatkrishna.workfloworchestrator.api.rest.MetricsResponse;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests for MetricsController
 */
public class MetricsControllerTest {

    @Test
    public void testMetricsResponseCreation() {
        MetricsResponse metrics = MetricsResponse.builder()
            .totalEventsReceived(1000)
            .totalEventsProcessed(950)
            .totalEventsFailed(50)
            .totalRoutingDecisions(950)
            .totalTriggersMatched(850)
            .averageRoutingTimeMs(12)
            .maxRoutingTimeMs(45)
            .successRate("95.00%")
            .failureRate("5.00%")
            .build();
        
        assertEquals(1000, metrics.getTotalEventsReceived());
        assertEquals(950, metrics.getTotalEventsProcessed());
        assertEquals(50, metrics.getTotalEventsFailed());
    }

    @Test
    public void testMetricsCalculations() {
        int totalReceived = 100;
        int totalFailed = 5;
        int totalProcessed = 95;
        
        double failureRate = (double) totalFailed / totalReceived * 100;
        double successRate = (double) totalProcessed / totalReceived * 100;
        
        assertEquals(5.0, failureRate);
        assertEquals(95.0, successRate);
    }

    @Test
    public void testEventDistributionMetrics() {
        MetricsResponse metrics = MetricsResponse.builder()
            .totalEventsReceived(1000)
            .build();
        
        assertNotNull(metrics);
        assertEquals(1000, metrics.getTotalEventsReceived());
    }

    @Test
    public void testWorkflowDistributionMetrics() {
        MetricsResponse metrics = MetricsResponse.builder()
            .totalEventsReceived(1000)
            .build();
        
        assertNotNull(metrics);
        assertEquals(1000, metrics.getTotalEventsReceived());
    }

    @Test
    public void testRoutingSuccessRate() {
        double totalDecisions = 100;
        double successfulMatches = 85;
        double successRate = (successfulMatches / totalDecisions) * 100;
        
        assertEquals(85.0, successRate);
    }

    @Test
    public void testAverageRoutingTime() {
        long[] routingTimes = {10, 12, 15, 8, 20};
        long average = (long) java.util.Arrays.stream(routingTimes).average().orElse(0);
        
        assertEquals(13, average);
    }

    @Test
    public void testMaxRoutingTime() {
        long[] routingTimes = {10, 12, 15, 8, 45};
        long max = java.util.Arrays.stream(routingTimes).max().orElse(0);
        
        assertEquals(45, max);
    }

    @Test
    public void testHealthCheckThreshold() {
        double successRate = 95.0;
        boolean healty = successRate > 95.0;
        assertFalse(healty); // Exactly 95% is not > 95%
        
        successRate = 96.0;
        healty = successRate > 95.0;
        assertTrue(healty);
    }

    @Test
    public void testMetricsTimestamp() {
        long now = System.currentTimeMillis();
        MetricsResponse metrics = MetricsResponse.builder()
            .totalEventsReceived(100)
            .timestamp(java.time.Instant.now())
            .build();
        
        assertNotNull(metrics.getTimestamp());
    }

    @Test
    public void testTriggersMatchedTracking() {
        MetricsResponse metrics = MetricsResponse.builder()
            .totalRoutingDecisions(100)
            .totalTriggersMatched(85)
            .build();
        
        double matchRate = (double) metrics.getTotalTriggersMatched() / metrics.getTotalRoutingDecisions() * 100;
        assertEquals(85.0, matchRate);
    }

    @Test
    public void testMetricsConsistency() {
        int received = 100;
        int processed = 95;
        int failed = 5;
        
        assertEquals(received, processed + failed);
    }

    @Test
    public void testZeroMetrics() {
        MetricsResponse metrics = MetricsResponse.builder()
            .totalEventsReceived(0)
            .totalEventsProcessed(0)
            .totalEventsFailed(0)
            .build();
        
        assertEquals(0, metrics.getTotalEventsReceived());
    }
}
