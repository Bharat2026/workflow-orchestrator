package com.bharatkrishna.workfloworchestrator.api.controller;

import com.bharatkrishna.workfloworchestrator.api.rest.MetricsResponse;
import com.bharatkrishna.workfloworchestrator.infrastructure.observability.EventMetrics;
import com.bharatkrishna.workfloworchestrator.infrastructure.observability.MetricsSnapshot;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.HashMap;
import java.util.Map;

/**
 * REST API for querying event and workflow metrics
 * 
 * Exposes real-time metrics about event processing, routing, and workflow execution
 */
@RestController
@RequestMapping("/api/v1/metrics")
public class MetricsController {
    
    private static final Logger logger = LoggerFactory.getLogger(MetricsController.class);
    
    private final EventMetrics eventMetrics;

    public MetricsController(EventMetrics eventMetrics) {
        this.eventMetrics = eventMetrics;
    }

    /**
     * Get current metrics snapshot
     * 
     * GET /api/v1/metrics
     */
    @GetMapping
    public ResponseEntity<MetricsResponse> getMetrics() {
        logger.debug("Metrics requested");
        
        MetricsSnapshot snapshot = eventMetrics.getSnapshot();
        
        MetricsResponse response = MetricsResponse.builder()
            .totalEventsReceived(snapshot.getTotalEventsReceived())
            .totalEventsProcessed(snapshot.getTotalEventsProcessed())
            .totalEventsFailed(snapshot.getTotalEventsFailed())
            .totalRoutingDecisions(snapshot.getTotalRoutingDecisions())
            .totalTriggersMatched(snapshot.getTotalTriggersMatched())
            .successRate(String.format("%.2f%%", snapshot.getSuccessRate()))
            .averageRoutingTimeMs(snapshot.getAverageRoutingTimeMs())
            .maxRoutingTimeMs(snapshot.getMaxRoutingTimeMs())
            .failureRate(String.format("%.2f%%", snapshot.getFailureRate()))
            .averageTriggersPerEvent(String.format("%.2f", snapshot.getAverageTriggersPerEvent()))
            .totalTimeoutExpired(snapshot.getTotalTimeoutExpired())
            .timestamp(Instant.now())
            .build();
        
        return ResponseEntity.ok(response);
    }

    /**
     * Get event type distribution
     * 
     * GET /api/v1/metrics/event-distribution
     */
    @GetMapping("/event-distribution")
    public ResponseEntity<Map<String, Object>> getEventDistribution() {
        logger.debug("Event distribution requested");
        
        Map<String, Object> response = new HashMap<>();
        response.put("distribution", eventMetrics.getEventTypeDistribution());
        response.put("total", eventMetrics.getSnapshot().getTotalEventsReceived());
        response.put("timestamp", Instant.now());
        
        return ResponseEntity.ok(response);
    }

    /**
     * Get workflow trigger distribution
     * 
     * GET /api/v1/metrics/workflow-distribution
     */
    @GetMapping("/workflow-distribution")
    public ResponseEntity<Map<String, Object>> getWorkflowDistribution() {
        logger.debug("Workflow distribution requested");
        
        Map<String, Object> response = new HashMap<>();
        response.put("distribution", eventMetrics.getWorkflowTriggerDistribution());
        response.put("total", eventMetrics.getSnapshot().getTotalTriggersMatched());
        response.put("timestamp", Instant.now());
        
        return ResponseEntity.ok(response);
    }

    /**
     * Get health status
     * 
     * GET /api/v1/metrics/health
     */
    @GetMapping("/health")
    public ResponseEntity<Map<String, Object>> health() {
        MetricsSnapshot snapshot = eventMetrics.getSnapshot();
        
        String status = snapshot.getSuccessRate() > 95.0 ? "UP" : "DEGRADED";
        
        Map<String, Object> health = new HashMap<>();
        health.put("status", status);
        health.put("successRate", String.format("%.2f%%", snapshot.getSuccessRate()));
        health.put("eventsProcessed", snapshot.getTotalEventsProcessed());
        health.put("timestamp", Instant.now());
        
        return ResponseEntity.ok(health);
    }
}
