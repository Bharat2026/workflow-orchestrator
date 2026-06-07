package com.orchestration.infrastructure.repository;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.bharatkrishna.workfloworchestrator.runtime.event.Event;
import com.bharatkrishna.workfloworchestrator.runtime.event.EventStatus;
import com.bharatkrishna.workfloworchestrator.runtime.event.EventTrigger;
import com.bharatkrishna.workfloworchestrator.runtime.event.WaitingStep;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * JDBC implementation of EventRepository.
 * 
 * Handles all persistence operations for event-driven workflow execution.
 */
@Slf4j
@Repository
public class JdbcEventRepository implements EventRepository {
    
    private final NamedParameterJdbcTemplate jdbcTemplate;
    private final ObjectMapper objectMapper;
    
    public JdbcEventRepository(NamedParameterJdbcTemplate jdbcTemplate, ObjectMapper objectMapper) {
        this.jdbcTemplate = jdbcTemplate;
        this.objectMapper = objectMapper;
    }
    
    // ==================== Event Storage ====================
    
    @Override
    @Transactional
    public Event saveEvent(Event event) {
        try {
            String payload = event.getPayload() != null 
                ? objectMapper.writeValueAsString(event.getPayload())
                : null;
            
            Map<String, Object> params = new HashMap<>();
            params.put("eventId", event.getId());
            params.put("eventType", event.getType());
            params.put("payload", payload);
            params.put("correlationId", event.getCorrelationId());
            params.put("executionId", event.getExecutionId());
            params.put("status", event.getStatus().toString());
            params.put("source", event.getSource());
            params.put("timestamp", Timestamp.from(event.getTimestamp()));
            params.put("processedAt", event.getProcessedAt() != null 
                ? Timestamp.from(event.getProcessedAt())
                : null);
            params.put("errorMessage", event.getErrorMessage());
            
            String sql = "INSERT INTO event_history " +
                "(event_id, event_type, payload, correlation_id, execution_id, status, source, timestamp, processed_at, error_message) " +
                "VALUES (:eventId, :eventType, :payload, :correlationId, :executionId, :status, :source, :timestamp, :processedAt, :errorMessage)";
            
            jdbcTemplate.update(sql, params);
            return event;
        } catch (Exception e) {
            log.error("Error saving event: {}", event.getId(), e);
            throw new RuntimeException("Failed to save event", e);
        }
    }
    
    @Override
    public Event getEventById(String eventId) {
        try {
            String sql = "SELECT * FROM event_history WHERE event_id = :eventId";
            Map<String, Object> params = new HashMap<>();
            params.put("eventId", eventId);
            
            List<Event> results = jdbcTemplate.query(sql, params, eventRowMapper());
            return results.isEmpty() ? null : results.get(0);
        } catch (Exception e) {
            log.error("Error retrieving event: {}", eventId, e);
            throw new RuntimeException("Failed to retrieve event", e);
        }
    }
    
    @Override
    public List<Event> getEventsByType(String eventType, int limit) {
        try {
            String sql = "SELECT * FROM event_history WHERE event_type = :eventType ORDER BY timestamp DESC LIMIT :limit";
            Map<String, Object> params = new HashMap<>();
            params.put("eventType", eventType);
            params.put("limit", limit);
            
            return jdbcTemplate.query(sql, params, eventRowMapper());
        } catch (Exception e) {
            log.error("Error retrieving events by type: {}", eventType, e);
            throw new RuntimeException("Failed to retrieve events", e);
        }
    }
    
    @Override
    public List<Event> getEventsByExecutionId(String executionId) {
        try {
            String sql = "SELECT * FROM event_history WHERE execution_id = :executionId ORDER BY timestamp DESC";
            Map<String, Object> params = new HashMap<>();
            params.put("executionId", executionId);
            
            return jdbcTemplate.query(sql, params, eventRowMapper());
        } catch (Exception e) {
            log.error("Error retrieving events by execution: {}", executionId, e);
            throw new RuntimeException("Failed to retrieve events", e);
        }
    }
    
    @Override
    public List<Event> getEventsByCorrelationId(String correlationId) {
        try {
            String sql = "SELECT * FROM event_history WHERE correlation_id = :correlationId ORDER BY timestamp DESC";
            Map<String, Object> params = new HashMap<>();
            params.put("correlationId", correlationId);
            
            return jdbcTemplate.query(sql, params, eventRowMapper());
        } catch (Exception e) {
            log.error("Error retrieving events by correlation: {}", correlationId, e);
            throw new RuntimeException("Failed to retrieve events", e);
        }
    }
    
    // ==================== Event Trigger Configuration ====================
    
    @Override
    @Transactional
    public EventTrigger createEventTrigger(EventTrigger trigger) {
        try {
            String filters = trigger.getFilters() != null
                ? objectMapper.writeValueAsString(trigger.getFilters())
                : null;
            
            Map<String, Object> params = new HashMap<>();
            params.put("eventType", trigger.getEventType());
            params.put("workflowDefinitionId", trigger.getWorkflowDefinitionId());
            params.put("filters", filters);
            params.put("active", trigger.isActive());
            params.put("createdBy", trigger.getCreatedBy());
            
            String sql = "INSERT INTO event_triggers " +
                "(event_type, workflow_definition_id, filters, is_active, created_by) " +
                "VALUES (:eventType, :workflowDefinitionId, :filters, :active, :createdBy)";
            
            jdbcTemplate.update(sql, params);
            return trigger;
        } catch (Exception e) {
            log.error("Error creating event trigger: {}", trigger.getEventType(), e);
            throw new RuntimeException("Failed to create event trigger", e);
        }
    }
    
    @Override
    public EventTrigger getEventTriggerByType(String eventType) {
        try {
            String sql = "SELECT * FROM event_triggers WHERE event_type = :eventType AND is_active = TRUE";
            Map<String, Object> params = new HashMap<>();
            params.put("eventType", eventType);
            
            List<EventTrigger> results = jdbcTemplate.query(sql, params, eventTriggerRowMapper());
            return results.isEmpty() ? null : results.get(0);
        } catch (Exception e) {
            log.error("Error retrieving event trigger: {}", eventType, e);
            throw new RuntimeException("Failed to retrieve event trigger", e);
        }
    }
    
    @Override
    public List<EventTrigger> getAllEventTriggers() {
        try {
            String sql = "SELECT * FROM event_triggers WHERE is_active = TRUE";
            return jdbcTemplate.query(sql, eventTriggerRowMapper());
        } catch (Exception e) {
            log.error("Error retrieving all event triggers", e);
            throw new RuntimeException("Failed to retrieve event triggers", e);
        }
    }
    
    @Override
    @Transactional
    public void deleteEventTrigger(Long triggerId) {
        try {
            String sql = "UPDATE event_triggers SET is_active = FALSE WHERE id = :id";
            Map<String, Object> params = new HashMap<>();
            params.put("id", triggerId);
            
            jdbcTemplate.update(sql, params);
        } catch (Exception e) {
            log.error("Error deleting event trigger: {}", triggerId, e);
            throw new RuntimeException("Failed to delete event trigger", e);
        }
    }
    
    // ==================== Event Routing ====================
    
    @Override
    public String getWorkflowIdForEvent(String eventType, Map<String, Object> payload) {
        try {
            EventTrigger trigger = getEventTriggerByType(eventType);
            if (trigger == null) {
                log.debug("No trigger found for event type: {}", eventType);
                return null;
            }
            
            if (!trigger.matchesFilters(payload)) {
                log.debug("Event payload does not match trigger filters for event type: {}", eventType);
                return null;
            }
            
            return trigger.getWorkflowDefinitionId();
        } catch (Exception e) {
            log.error("Error looking up workflow for event: {}", eventType, e);
            throw new RuntimeException("Failed to lookup workflow for event", e);
        }
    }
    
    // ==================== Waiting Step Tracking ====================
    
    @Override
    @Transactional
    public void saveWaitingStep(Long executionId, String stepId, String eventType, long timeoutMs) {
        try {
            Instant timeoutAt = Instant.now().plusMillis(timeoutMs);
            
            Map<String, Object> params = new HashMap<>();
            params.put("executionId", executionId);
            params.put("stepId", stepId);
            params.put("eventType", eventType);
            params.put("timeoutAt", Timestamp.from(timeoutAt));
            
            String sql = "INSERT INTO waiting_steps " +
                "(execution_id, step_id, event_type, timeout_at) " +
                "VALUES (:executionId, :stepId, :eventType, :timeoutAt)";
            
            jdbcTemplate.update(sql, params);
        } catch (Exception e) {
            log.error("Error saving waiting step: executionId={}, stepId={}", executionId, stepId, e);
            throw new RuntimeException("Failed to save waiting step", e);
        }
    }
    
    @Override
    @Transactional
    public void removeWaitingStep(Long executionId, String stepId) {
        try {
            String sql = "DELETE FROM waiting_steps WHERE execution_id = :executionId AND step_id = :stepId";
            Map<String, Object> params = new HashMap<>();
            params.put("executionId", executionId);
            params.put("stepId", stepId);
            
            jdbcTemplate.update(sql, params);
        } catch (Exception e) {
            log.error("Error removing waiting step: executionId={}, stepId={}", executionId, stepId, e);
            throw new RuntimeException("Failed to remove waiting step", e);
        }
    }
    
    @Override
    public List<WaitingStep> getWaitingStepsForEvent(String eventType) {
        try {
            String sql = "SELECT * FROM waiting_steps WHERE event_type = :eventType AND timeout_at > NOW()";
            Map<String, Object> params = new HashMap<>();
            params.put("eventType", eventType);
            
            return jdbcTemplate.query(sql, params, waitingStepRowMapper());
        } catch (Exception e) {
            log.error("Error retrieving waiting steps for event: {}", eventType, e);
            throw new RuntimeException("Failed to retrieve waiting steps", e);
        }
    }
    
    @Override
    public List<WaitingStep> getExpiredWaitingSteps() {
        try {
            String sql = "SELECT * FROM waiting_steps WHERE timeout_at <= NOW()";
            return jdbcTemplate.query(sql, waitingStepRowMapper());
        } catch (Exception e) {
            log.error("Error retrieving expired waiting steps", e);
            throw new RuntimeException("Failed to retrieve expired waiting steps", e);
        }
    }
    
    // ==================== Event Status Updates ====================
    
    @Override
    @Transactional
    public void updateEventStatus(String eventId, EventStatus status) {
        try {
            String sql = "UPDATE event_history SET status = :status WHERE event_id = :eventId";
            Map<String, Object> params = new HashMap<>();
            params.put("status", status.toString());
            params.put("eventId", eventId);
            
            jdbcTemplate.update(sql, params);
        } catch (Exception e) {
            log.error("Error updating event status: eventId={}", eventId, e);
            throw new RuntimeException("Failed to update event status", e);
        }
    }
    
    @Override
    @Transactional
    public void markEventProcessed(String eventId, String executionId) {
        try {
            String sql = "UPDATE event_history SET status = :status, execution_id = :executionId, processed_at = NOW() WHERE event_id = :eventId";
            Map<String, Object> params = new HashMap<>();
            params.put("status", EventStatus.PROCESSED.toString());
            params.put("executionId", executionId);
            params.put("eventId", eventId);
            
            jdbcTemplate.update(sql, params);
        } catch (Exception e) {
            log.error("Error marking event processed: eventId={}", eventId, e);
            throw new RuntimeException("Failed to mark event processed", e);
        }
    }
    
    // ==================== Row Mappers ====================
    
    private RowMapper<Event> eventRowMapper() {
        return (rs, rowNum) -> {
            try {
                Event.EventBuilder builder = Event.builder()
                    .id(rs.getString("event_id"))
                    .type(rs.getString("event_type"))
                    .correlationId(rs.getString("correlation_id"))
                    .executionId(rs.getString("execution_id"))
                    .status(EventStatus.valueOf(rs.getString("status")))
                    .source(rs.getString("source"))
                    .timestamp(rs.getTimestamp("timestamp").toInstant())
                    .errorMessage(rs.getString("error_message"));
                
                String payloadJson = rs.getString("payload");
                if (payloadJson != null) {
                    builder.payload(objectMapper.readValue(payloadJson, Object.class));
                }
                
                Timestamp processedAt = rs.getTimestamp("processed_at");
                if (processedAt != null) {
                    builder.processedAt(processedAt.toInstant());
                }
                
                return builder.build();
            } catch (Exception e) {
                log.error("Error mapping event row", e);
                throw new RuntimeException("Failed to map event", e);
            }
        };
    }
    
    private RowMapper<EventTrigger> eventTriggerRowMapper() {
        return (rs, rowNum) -> {
            try {
                EventTrigger.EventTriggerBuilder builder = EventTrigger.builder()
                    .id(rs.getLong("id"))
                    .eventType(rs.getString("event_type"))
                    .workflowDefinitionId(rs.getString("workflow_definition_id"))
                    .active(rs.getBoolean("is_active"))
                    .createdAt(rs.getTimestamp("created_at").toInstant())
                    .createdBy(rs.getString("created_by"));
                
                String filtersJson = rs.getString("filters");
                if (filtersJson != null) {
                    builder.filters(objectMapper.readValue(filtersJson, Map.class));
                }
                
                return builder.build();
            } catch (Exception e) {
                log.error("Error mapping event trigger row", e);
                throw new RuntimeException("Failed to map event trigger", e);
            }
        };
    }
    
    private RowMapper<WaitingStep> waitingStepRowMapper() {
        return (rs, rowNum) -> WaitingStep.builder()
            .id(rs.getLong("id"))
            .executionId(rs.getLong("execution_id"))
            .stepId(rs.getString("step_id"))
            .eventType(rs.getString("event_type"))
            .timeoutAt(rs.getTimestamp("timeout_at").toInstant())
            .createdAt(rs.getTimestamp("created_at").toInstant())
            .build();
    }
}
