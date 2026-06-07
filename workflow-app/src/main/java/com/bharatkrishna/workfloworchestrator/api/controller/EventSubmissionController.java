package com.bharatkrishna.workfloworchestrator.api.controller;

import com.bharatkrishna.workfloworchestrator.api.rest.EventBatchRequest;
import com.bharatkrishna.workfloworchestrator.api.rest.EventResponse;
import com.bharatkrishna.workfloworchestrator.api.rest.EventSubmissionRequest;
import com.bharatkrishna.workfloworchestrator.runtime.event.Event;
import com.bharatkrishna.workfloworchestrator.runtime.event.EventStatus;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * REST API for submitting events into the workflow engine
 * 
 * Accepts external events and routes them through the event-driven workflow system
 */
@RestController
@RequestMapping("/api/v1/events")
public class EventSubmissionController {
    
    private static final Logger logger = LoggerFactory.getLogger(EventSubmissionController.class);

    /**
     * Submit a new event to trigger workflows
     * 
     * POST /api/v1/events
     * 
     * @param request Event submission request
     * @return Event with assigned ID and timestamp
     */
    @PostMapping
    public ResponseEntity<EventResponse> submitEvent(@RequestBody EventSubmissionRequest request) {
        logger.info("Event submission received: type={}, source={}", 
            request.getType(), request.getSource());
        
        // Validate request
        if (request.getType() == null || request.getType().isEmpty()) {
            return ResponseEntity.badRequest().build();
        }
        
        // Create event with generated ID
        Event event = Event.builder()
            .id(UUID.randomUUID().toString())
            .type(request.getType())
            .payload(request.getPayload())
            .source(request.getSource() != null ? request.getSource() : "REST_API")
            .correlationId(request.getCorrelationId() != null ? 
                request.getCorrelationId() : UUID.randomUUID().toString())
            .timestamp(Instant.now())
            .status(EventStatus.PENDING)
            .build();
        
        // In production, would:
        // 1. Save event to repository
        // 2. Route via EventRoutingEngine
        // 3. Trigger matching workflows
        
        logger.info("Event created: id={}, type={}", event.getId(), event.getType());
        
        EventResponse response = EventResponse.builder()
            .id(event.getId())
            .type(event.getType())
            .source(event.getSource())
            .correlationId(event.getCorrelationId())
            .timestamp(event.getTimestamp())
            .status(event.getStatus())
            .message("Event submitted successfully")
            .build();
        
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    /**
     * Batch submit multiple events
     * 
     * POST /api/v1/events/batch
     */
    @PostMapping("/batch")
    public ResponseEntity<Map<String, Object>> submitBatch(@RequestBody EventBatchRequest request) {
        logger.info("Batch submission received: {} events", request.getEvents().size());
        
        int successful = 0;
        int failed = 0;
        
        for (EventSubmissionRequest eventReq : request.getEvents()) {
            try {
                submitEvent(eventReq);
                successful++;
            } catch (Exception e) {
                logger.error("Failed to submit event: {}", e.getMessage());
                failed++;
            }
        }
        
        Map<String, Object> result = new HashMap<>();
        result.put("submitted", request.getEvents().size());
        result.put("successful", successful);
        result.put("failed", failed);
        result.put("timestamp", Instant.now());
        
        return ResponseEntity.ok(result);
    }

    /**
     * Get event by ID
     * 
     * GET /api/v1/events/{eventId}
     */
    @GetMapping("/{eventId}")
    public ResponseEntity<EventResponse> getEvent(@PathVariable String eventId) {
        logger.debug("Event retrieval requested: {}", eventId);
        
        // In production, would retrieve from EventRepository
        // For now, return 404
        return ResponseEntity.notFound().build();
    }

    /**
     * Get events by type
     * 
     * GET /api/v1/events?type=ORDER_CONFIRMED&limit=10
     */
    @GetMapping
    public ResponseEntity<Map<String, Object>> getEventsByType(
            @RequestParam String type,
            @RequestParam(defaultValue = "10") int limit) {
        
        logger.debug("Events query: type={}, limit={}", type, limit);
        
        Map<String, Object> response = new HashMap<>();
        response.put("type", type);
        response.put("limit", limit);
        response.put("count", 0);
        response.put("events", new Object[]{});
        response.put("timestamp", Instant.now());
        
        // In production, would query EventRepository
        
        return ResponseEntity.ok(response);
    }

    /**
     * Health check for event acceptance
     * 
     * GET /api/v1/events/health
     */
    @GetMapping("/health")
    public ResponseEntity<Map<String, String>> health() {
        Map<String, String> health = new HashMap<>();
        health.put("status", "UP");
        health.put("service", "event-submission");
        health.put("timestamp", Instant.now().toString());
        return ResponseEntity.ok(health);
    }
}
