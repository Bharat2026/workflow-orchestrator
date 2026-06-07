package com.bharatkrishna.workfloworchestrator.infrastructure.observability;

import com.bharatkrishna.workfloworchestrator.runtime.event.Event;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Instant;
import java.util.*;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Event audit trail recorder - maintains event-driven workflow history
 * for debugging, compliance, and observability
 */
public class EventAuditTrail {
    
    private static final Logger logger = LoggerFactory.getLogger(EventAuditTrail.class);
    
    private final List<AuditEntry> entries = new CopyOnWriteArrayList<>();
    private final int maxEntries;

    public EventAuditTrail(int maxEntries) {
        this.maxEntries = maxEntries;
    }

    /**
     * Record an event received
     */
    public void recordEventReceived(Event event) {
        addEntry(AuditEntry.builder()
            .timestamp(Instant.now())
            .eventType("EVENT_RECEIVED")
            .eventId(event.getId())
            .eventPayloadType(event.getType())
            .source(event.getSource())
            .correlationId(event.getCorrelationId())
            .executionId(event.getExecutionId())
            .details("Event received from source")
            .build());
        
        logger.debug("Event received: {} (type: {})", event.getId(), event.getType());
    }

    /**
     * Record routing decision
     */
    public void recordRoutingDecision(String eventId, String eventType, 
                                     List<String> matchedWorkflows, long routingTimeMs) {
        addEntry(AuditEntry.builder()
            .timestamp(Instant.now())
            .eventType("ROUTING_DECISION")
            .eventId(eventId)
            .eventPayloadType(eventType)
            .details(String.format("Routed to %d workflows in %dms", 
                matchedWorkflows.size(), routingTimeMs))
            .targetWorkflows(matchedWorkflows)
            .build());
        
        logger.info("Routing decision: {} -> {} workflows ({}ms)", 
            eventId, matchedWorkflows.size(), routingTimeMs);
    }

    /**
     * Record workflow execution triggered
     */
    public void recordWorkflowTriggered(String eventId, String workflowId, String executionId) {
        addEntry(AuditEntry.builder()
            .timestamp(Instant.now())
            .eventType("WORKFLOW_TRIGGERED")
            .eventId(eventId)
            .workflowId(workflowId)
            .executionId(executionId)
            .details("Workflow execution started")
            .build());
        
        logger.info("Workflow triggered: {} -> {} (execution: {})", 
            eventId, workflowId, executionId);
    }

    /**
     * Record timeout expiration
     */
    public void recordTimeoutExpired(String executionId, String stepId, long waitedMs) {
        addEntry(AuditEntry.builder()
            .timestamp(Instant.now())
            .eventType("TIMEOUT_EXPIRED")
            .executionId(executionId)
            .stepId(stepId)
            .details(String.format("Timeout expired after %dms", waitedMs))
            .build());
        
        logger.warn("Timeout expired: execution {} step {} (waited {}ms)", 
            executionId, stepId, waitedMs);
    }

    /**
     * Record error condition
     */
    public void recordError(String eventId, String errorMessage, Exception cause) {
        addEntry(AuditEntry.builder()
            .timestamp(Instant.now())
            .eventType("ERROR")
            .eventId(eventId)
            .details(errorMessage)
            .errorMessage(cause != null ? cause.getMessage() : errorMessage)
            .build());
        
        logger.error("Error processing event {}: {}", eventId, errorMessage, cause);
    }

    /**
     * Get audit entries within time range
     */
    public List<AuditEntry> getEntriesSince(Instant since) {
        return entries.stream()
            .filter(entry -> entry.getTimestamp().isAfter(since))
            .toList();
    }

    /**
     * Get audit entries for execution
     */
    public List<AuditEntry> getEntriesForExecution(String executionId) {
        return entries.stream()
            .filter(entry -> executionId.equals(entry.getExecutionId()))
            .toList();
    }

    /**
     * Get audit entries for event
     */
    public List<AuditEntry> getEntriesForEvent(String eventId) {
        return entries.stream()
            .filter(entry -> eventId.equals(entry.getEventId()))
            .toList();
    }

    /**
     * Clear old entries when max size is exceeded
     */
    private void addEntry(AuditEntry entry) {
        entries.add(entry);
        
        // Keep only recent entries
        if (entries.size() > maxEntries) {
            entries.subList(0, entries.size() - maxEntries).clear();
        }
    }

    /**
     * Get all entries
     */
    public List<AuditEntry> getAllEntries() {
        return new ArrayList<>(entries);
    }

    /**
     * Clear all entries
     */
    public void clear() {
        entries.clear();
    }
}
