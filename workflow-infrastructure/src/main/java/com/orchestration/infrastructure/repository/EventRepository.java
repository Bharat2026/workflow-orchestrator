package com.orchestration.infrastructure.repository;

import com.bharatkrishna.workfloworchestrator.runtime.event.Event;
import com.bharatkrishna.workfloworchestrator.runtime.event.EventStatus;
import com.bharatkrishna.workfloworchestrator.runtime.event.EventTrigger;
import com.bharatkrishna.workfloworchestrator.runtime.event.WaitingStep;

import java.util.List;
import java.util.Map;

/**
 * Repository for event storage and retrieval.
 * 
 * Handles:
 * - Event persistence (immutable audit trail)
 * - Event trigger configuration (which events start which workflows)
 * - Waiting step tracking (which workflows are paused waiting for events)
 */
public interface EventRepository {
    
    // ==================== Event Storage ====================
    
    /**
     * Save an event to the audit trail.
     */
    Event saveEvent(Event event);
    
    /**
     * Get event by ID.
     */
    Event getEventById(String eventId);
    
    /**
     * Get recent events of a specific type (limit results for performance).
     */
    List<Event> getEventsByType(String eventType, int limit);
    
    /**
     * Get all events for a specific workflow execution.
     */
    List<Event> getEventsByExecutionId(String executionId);
    
    /**
     * Get events by correlation ID (for multi-execution scenarios).
     */
    List<Event> getEventsByCorrelationId(String correlationId);
    
    
    // ==================== Event Trigger Configuration ====================
    
    /**
     * Create a new event trigger (which events start which workflows).
     */
    EventTrigger createEventTrigger(EventTrigger trigger);
    
    /**
     * Get trigger configuration for a specific event type.
     */
    EventTrigger getEventTriggerByType(String eventType);
    
    /**
     * Get all active event triggers.
     */
    List<EventTrigger> getAllEventTriggers();
    
    /**
     * Disable an event trigger.
     */
    void deleteEventTrigger(Long triggerId);
    
    
    // ==================== Event Routing ====================
    
    /**
     * Look up which workflow should be triggered by this event.
     * Returns workflow definition ID or null if no matching trigger.
     * 
     * Checks both that trigger exists and payload matches filters.
     */
    String getWorkflowIdForEvent(String eventType, Map<String, Object> payload);
    
    
    // ==================== Waiting Step Tracking ====================
    
    /**
     * Record that a step is waiting for an event.
     */
    void saveWaitingStep(Long executionId, String stepId, String eventType, long timeoutMs);
    
    /**
     * Remove a waiting step after event arrives or timeout occurs.
     */
    void removeWaitingStep(Long executionId, String stepId);
    
    /**
     * Get all steps waiting for a specific event type.
     * Used to find which workflows should resume when event arrives.
     */
    List<WaitingStep> getWaitingStepsForEvent(String eventType);
    
    /**
     * Get steps that have exceeded their timeout.
     * Used by timeout poller to clean up expired waits.
     */
    List<WaitingStep> getExpiredWaitingSteps();
    
    
    // ==================== Event Status Updates ====================
    
    /**
     * Update event status (PENDING → PROCESSED, etc.).
     */
    void updateEventStatus(String eventId, EventStatus status);
    
    /**
     * Mark event as successfully processed and link to execution.
     */
    void markEventProcessed(String eventId, String executionId);
}
