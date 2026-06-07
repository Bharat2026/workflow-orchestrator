package com.bharatkrishna.workfloworchestrator.infrastructure.observability;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests for EventAuditTrail
 */
public class EventAuditTrailTest {

    private EventAuditTrail trail;

    @BeforeEach
    public void setUp() {
        trail = new EventAuditTrail(100);
    }

    @Test
    public void testRecordEventReceived() {
        // Create a minimal Event for testing
        com.bharatkrishna.workfloworchestrator.runtime.event.Event event = 
            com.bharatkrishna.workfloworchestrator.runtime.event.Event.builder()
                .id("evt-123")
                .type("ORDER_CONFIRMED")
                .source("order-service")
                .correlationId("corr-123")
                .executionId("exec-123")
                .build();
        
        trail.recordEventReceived(event);
        
        List<AuditEntry> entries = trail.getAllEntries();
        assertEquals(1, entries.size());
        assertEquals("EVENT_RECEIVED", entries.get(0).getEventType());
    }

    @Test
    public void testRecordRoutingDecision() {
        trail.recordRoutingDecision("evt-123", "ORDER_CONFIRMED", 
            List.of("payment-workflow", "notification-workflow"), 25);
        
        List<AuditEntry> entries = trail.getAllEntries();
        assertEquals(1, entries.size());
        assertEquals("ROUTING_DECISION", entries.get(0).getEventType());
        assertEquals(2, entries.get(0).getTargetWorkflows().size());
    }

    @Test
    public void testRecordWorkflowTriggered() {
        trail.recordWorkflowTriggered("evt-123", "payment-workflow", "exec-456");
        
        List<AuditEntry> entries = trail.getAllEntries();
        assertEquals(1, entries.size());
        assertEquals("WORKFLOW_TRIGGERED", entries.get(0).getEventType());
    }

    @Test
    public void testRecordTimeoutExpired() {
        trail.recordTimeoutExpired("exec-123", "step-1", 3600000);
        
        List<AuditEntry> entries = trail.getAllEntries();
        assertEquals(1, entries.size());
        assertEquals("TIMEOUT_EXPIRED", entries.get(0).getEventType());
    }

    @Test
    public void testRecordError() {
        Exception cause = new RuntimeException("Test error");
        trail.recordError("evt-123", "Error processing event", cause);
        
        List<AuditEntry> entries = trail.getAllEntries();
        assertEquals(1, entries.size());
        assertEquals("ERROR", entries.get(0).getEventType());
        assertNotNull(entries.get(0).getErrorMessage());
    }

    @Test
    public void testGetEntriesForExecution() {
        trail.recordWorkflowTriggered("evt-123", "workflow-1", "exec-123");
        trail.recordWorkflowTriggered("evt-124", "workflow-2", "exec-456");
        trail.recordWorkflowTriggered("evt-125", "workflow-3", "exec-123");
        
        List<AuditEntry> entries = trail.getEntriesForExecution("exec-123");
        assertEquals(2, entries.size());
    }

    @Test
    public void testGetEntriesForEvent() {
        trail.recordRoutingDecision("evt-123", "ORDER_CONFIRMED", List.of(), 10);
        trail.recordRoutingDecision("evt-124", "PAYMENT", List.of(), 15);
        trail.recordError("evt-123", "error", null);
        
        List<AuditEntry> entries = trail.getEntriesForEvent("evt-123");
        assertEquals(2, entries.size());
    }

    @Test
    public void testMaxEntries() {
        EventAuditTrail smallTrail = new EventAuditTrail(5);
        
        for (int i = 0; i < 10; i++) {
            smallTrail.recordTimeoutExpired("exec-" + i, "step-1", 1000);
        }
        
        // Should only keep last 5
        assertEquals(5, smallTrail.getAllEntries().size());
    }

    @Test
    public void testClear() {
        trail.recordTimeoutExpired("exec-123", "step-1", 1000);
        trail.recordTimeoutExpired("exec-124", "step-2", 2000);
        
        assertEquals(2, trail.getAllEntries().size());
        
        trail.clear();
        assertEquals(0, trail.getAllEntries().size());
    }

    @Test
    public void testGetEntriesSince() {
        Instant before = Instant.now();
        
        // Record an entry
        trail.recordTimeoutExpired("exec-123", "step-1", 1000);
        
        Instant middle = Instant.now();
        
        // Get entries since before - should include our entry
        List<AuditEntry> entries = trail.getEntriesSince(before.minusSeconds(1));
        assertTrue(entries.size() > 0);
        
        // Get entries since after - should be empty
        List<AuditEntry> futureEntries = trail.getEntriesSince(middle.plusSeconds(1));
        assertEquals(0, futureEntries.size());
    }

    @Test
    public void testAuditEntryToString() {
        AuditEntry entry = AuditEntry.builder()
            .timestamp(Instant.now())
            .eventType("TEST_EVENT")
            .eventId("evt-123")
            .executionId("exec-456")
            .details("Test details")
            .build();
        
        String str = entry.toString();
        assertTrue(str.contains("TEST_EVENT"));
        assertTrue(str.contains("evt-123"));
    }
}
