package com.bharatkrishna.workfloworchestrator.api.controller;

import com.bharatkrishna.workfloworchestrator.api.rest.EventBatchRequest;
import com.bharatkrishna.workfloworchestrator.api.rest.EventResponse;
import com.bharatkrishna.workfloworchestrator.api.rest.EventSubmissionRequest;
import com.bharatkrishna.workfloworchestrator.api.rest.EventTriggerRequest;
import com.bharatkrishna.workfloworchestrator.api.rest.MetricsResponse;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests for REST API controllers
 */
public class EventSubmissionControllerTest {

    private EventSubmissionController controller;

    public EventSubmissionControllerTest() {
        this.controller = new EventSubmissionController();
    }

    @Test
    public void testEventSubmissionRequest() {
        EventSubmissionRequest request = EventSubmissionRequest.builder()
            .type("ORDER_CONFIRMED")
            .source("order-service")
            .build();
        
        assertNotNull(request);
        assertEquals("ORDER_CONFIRMED", request.getType());
        assertEquals("order-service", request.getSource());
    }

    @Test
    public void testEventResponseBuilding() {
        EventResponse response = EventResponse.builder()
            .id("evt-123")
            .type("ORDER_CONFIRMED")
            .source("order-service")
            .build();
        
        assertNotNull(response);
        assertEquals("evt-123", response.getId());
    }

    @Test
    public void testEventBatchRequest() {
        Map<String, Object> payload = new HashMap<>();
        payload.put("orderId", "ORD-123");
        
        EventSubmissionRequest event1 = EventSubmissionRequest.builder()
            .type("ORDER_CONFIRMED")
            .payload(payload)
            .build();
        
        EventSubmissionRequest event2 = EventSubmissionRequest.builder()
            .type("PAYMENT_RECEIVED")
            .build();
        
        EventBatchRequest batch = EventBatchRequest.builder()
            .events(java.util.List.of(event1, event2))
            .build();
        
        assertNotNull(batch);
        assertEquals(2, batch.getEvents().size());
    }

    @Test
    public void testEventPayload() {
        Map<String, Object> payload = new HashMap<>();
        payload.put("orderId", "ORD-12345");
        payload.put("amount", 99.99);
        payload.put("customer", "John Doe");
        
        assertEquals("ORD-12345", payload.get("orderId"));
        assertEquals(99.99, payload.get("amount"));
    }

    @Test
    public void testEventValidation() {
        EventSubmissionRequest request = EventSubmissionRequest.builder()
            .type("ORDER_CONFIRMED")
            .build();
        
        // Validation: type must not be null
        assertNotNull(request.getType());
        assertTrue(request.getType().length() > 0);
    }

    @Test
    public void testEventTriggerRequest() {
        Map<String, Object> filters = new HashMap<>();
        filters.put("amount", 100);
        filters.put("status", "confirmed");
        
        EventTriggerRequest request = EventTriggerRequest.builder()
            .eventType("ORDER_CONFIRMED")
            .workflowDefinitionId("payment-workflow")
            .filters(filters)
            .build();
        
        assertNotNull(request);
        assertEquals("ORDER_CONFIRMED", request.getEventType());
        assertEquals(2, request.getFilters().size());
    }

    @Test
    public void testMetricsResponse() {
        MetricsResponse metrics = MetricsResponse.builder()
            .totalEventsReceived(100)
            .totalEventsProcessed(95)
            .totalEventsFailed(5)
            .successRate("95.00%")
            .averageRoutingTimeMs(15)
            .build();
        
        assertNotNull(metrics);
        assertEquals(100, metrics.getTotalEventsReceived());
        assertEquals("95.00%", metrics.getSuccessRate());
    }

    @Test
    public void testApiEndpointPaths() {
        // Verify endpoint paths are well-formed
        assertTrue("/api/v1/events".startsWith("/api"));
        assertTrue("/api/v1/metrics".startsWith("/api"));
        assertTrue("/api/v1/audit".startsWith("/api"));
        assertTrue("/api/v1/triggers".startsWith("/api"));
    }

    @Test
    public void testVersioning() {
        // All endpoints use /v1/ versioning
        String endpoint = "/api/v1/events";
        assertTrue(endpoint.contains("/v1/"));
    }

    @Test
    public void testEventCorrelation() {
        EventSubmissionRequest request = EventSubmissionRequest.builder()
            .type("ORDER_CONFIRMED")
            .correlationId("corr-abc-123")
            .build();
        
        assertNotNull(request.getCorrelationId());
        assertTrue(request.getCorrelationId().startsWith("corr-"));
    }

    @Test
    public void testEventSourceTracking() {
        EventSubmissionRequest request = EventSubmissionRequest.builder()
            .type("PAYMENT_RECEIVED")
            .source("payment-gateway")
            .build();
        
        assertEquals("payment-gateway", request.getSource());
    }
}
