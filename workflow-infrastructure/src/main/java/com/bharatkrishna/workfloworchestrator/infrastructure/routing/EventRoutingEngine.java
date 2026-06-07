package com.bharatkrishna.workfloworchestrator.infrastructure.routing;

import com.orchestration.infrastructure.repository.EventRepository;
import com.bharatkrishna.workfloworchestrator.runtime.event.Event;
import com.bharatkrishna.workfloworchestrator.runtime.event.EventTrigger;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.*;
import java.util.stream.Collectors;

/**
 * Event routing engine that matches events against configured triggers
 * and routes them to associated workflows
 */
public class EventRoutingEngine {
    private static final Logger logger = LoggerFactory.getLogger(EventRoutingEngine.class);
    
    private final EventRepository eventRepository;

    public EventRoutingEngine(EventRepository eventRepository) {
        this.eventRepository = eventRepository;
    }

    /**
     * Routes an event to all matching workflow triggers
     * 
     * @param event The event to route
     * @return List of workflow definition IDs that should process this event
     */
    public List<String> routeEvent(Event event) {
        logger.debug("Routing event: {} (type: {})", event.getId(), event.getType());
        
        // Find all active triggers for this event type
        List<EventTrigger> allTriggers = eventRepository.getAllEventTriggers();
        List<EventTrigger> triggers = allTriggers.stream()
            .filter(trigger -> trigger.getEventType().equals(event.getType()))
            .collect(Collectors.toList());
        
        // Filter triggers based on their expressions
        List<String> targetWorkflows = triggers.stream()
            .filter(trigger -> matchesTrigger(event, trigger))
            .map(EventTrigger::getWorkflowDefinitionId)
            .distinct()
            .collect(Collectors.toList());
        
        logger.info("Event {} matched {} trigger(s), routing to {} workflow(s)", 
            event.getId(), triggers.size(), targetWorkflows.size());
        
        return targetWorkflows;
    }

    /**
     * Gets triggers matching a specific workflow
     * 
     * @param workflowDefinitionId The workflow ID
     * @return List of event types that can trigger this workflow
     */
    public List<String> getTriggeringEventTypes(String workflowDefinitionId) {
        return eventRepository.getAllEventTriggers().stream()
            .filter(trigger -> trigger.getWorkflowDefinitionId().equals(workflowDefinitionId))
            .map(EventTrigger::getEventType)
            .distinct()
            .collect(Collectors.toList());
    }

    /**
     * Checks if an event matches a trigger's filter criteria
     */
    private boolean matchesTrigger(Event event, EventTrigger trigger) {
        Map<String, Object> filters = trigger.getFilters();
        
        if (filters == null || filters.isEmpty()) {
            // No filters = trigger accepts all events of this type
            return true;
        }
        
        // All filters must match (AND logic)
        return filters.entrySet().stream()
            .allMatch(entry -> {
                String fieldName = entry.getKey();
                Object filterValue = entry.getValue();
                
                Object eventValue = extractEventValue(event, fieldName);
                return eventValue != null && eventValue.equals(filterValue);
            });
    }

    /**
     * Extracts a value from event by field path
     * Supports nested paths like "order.status"
     */
    private Object extractEventValue(Event event, String fieldPath) {
        String[] parts = fieldPath.split("\\.");
        
        // Start with event properties
        Object current = null;
        
        String mainField = parts[0].toLowerCase();
        switch(mainField) {
            case "type" -> current = event.getType();
            case "source" -> current = event.getSource();
            case "correlationid" -> current = event.getCorrelationId();
            case "status" -> current = event.getStatus();
            default -> {
                // Try payload
                Object payloadObj = event.getPayload();
                if (payloadObj instanceof Map) {
                    @SuppressWarnings("unchecked")
                    Map<String, Object> payloadMap = (Map<String, Object>) payloadObj;
                    current = payloadMap.get(parts[0]);
                }
            }
        }
        
        // Navigate nested paths
        for (int i = 1; i < parts.length && current != null; i++) {
            if (current instanceof Map) {
                try {
                    @SuppressWarnings("unchecked")
                    Map<String, Object> mapCurrent = (Map<String, Object>) current;
                    current = mapCurrent.get(parts[i]);
                } catch (ClassCastException e) {
                    return null;
                }
            } else {
                return null;
            }
        }
        
        return current;
    }

    /**
     * Registers a new event trigger for a workflow
     */
    public EventTrigger registerTrigger(EventTrigger trigger) {
        logger.info("Registering trigger: {} for workflow: {}", 
            trigger.getEventType(), trigger.getWorkflowDefinitionId());
        return eventRepository.createEventTrigger(trigger);
    }

    /**
     * Unregisters/deactivates an event trigger
     */
    public void unregisterTrigger(long triggerId) {
        logger.info("Unregistering trigger: {}", triggerId);
        eventRepository.deleteEventTrigger(triggerId);
    }

    /**
     * Lists all active triggers
     */
    public List<EventTrigger> listActiveTriggers() {
        return eventRepository.getAllEventTriggers();
    }
}
