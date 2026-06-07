package com.bharatkrishna.workfloworchestrator.api.controller;

import com.bharatkrishna.workfloworchestrator.infrastructure.observability.AuditEntry;
import com.bharatkrishna.workfloworchestrator.infrastructure.observability.EventAuditTrail;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * REST API for querying audit trail of event-driven workflows
 * 
 * Provides detailed history of event processing, routing, and workflow execution
 */
@RestController
@RequestMapping("/api/v1/audit")
public class AuditTrailController {
    
    private static final Logger logger = LoggerFactory.getLogger(AuditTrailController.class);
    
    private final EventAuditTrail auditTrail;

    public AuditTrailController(EventAuditTrail auditTrail) {
        this.auditTrail = auditTrail;
    }

    /**
     * Get audit entries for a specific workflow execution
     * 
     * GET /api/v1/audit/execution/{executionId}
     */
    @GetMapping("/execution/{executionId}")
    public ResponseEntity<Map<String, Object>> getExecutionAudit(@PathVariable String executionId) {
        logger.debug("Audit query for execution: {}", executionId);
        
        List<AuditEntry> entries = auditTrail.getEntriesForExecution(executionId);
        
        Map<String, Object> response = new HashMap<>();
        response.put("executionId", executionId);
        response.put("entries", entries);
        response.put("count", entries.size());
        response.put("timestamp", Instant.now());
        
        return ResponseEntity.ok(response);
    }

    /**
     * Get audit entries for a specific event
     * 
     * GET /api/v1/audit/event/{eventId}
     */
    @GetMapping("/event/{eventId}")
    public ResponseEntity<Map<String, Object>> getEventAudit(@PathVariable String eventId) {
        logger.debug("Audit query for event: {}", eventId);
        
        List<AuditEntry> entries = auditTrail.getEntriesForEvent(eventId);
        
        Map<String, Object> response = new HashMap<>();
        response.put("eventId", eventId);
        response.put("entries", entries);
        response.put("count", entries.size());
        response.put("timestamp", Instant.now());
        
        return ResponseEntity.ok(response);
    }

    /**
     * Get all audit entries
     * 
     * GET /api/v1/audit
     */
    @GetMapping
    public ResponseEntity<Map<String, Object>> getAllEntries() {
        logger.debug("All audit entries requested");
        
        List<AuditEntry> entries = auditTrail.getAllEntries();
        
        Map<String, Object> response = new HashMap<>();
        response.put("entries", entries);
        response.put("count", entries.size());
        response.put("timestamp", Instant.now());
        
        return ResponseEntity.ok(response);
    }

    /**
     * Get audit entries since a specific time
     * 
     * GET /api/v1/audit/since?timestamp=2026-04-20T06:00:00Z
     */
    @GetMapping("/since")
    public ResponseEntity<Map<String, Object>> getEntriesSince(
            @RequestParam String timestamp) {
        
        logger.debug("Audit query since: {}", timestamp);
        
        try {
            Instant since = Instant.parse(timestamp);
            List<AuditEntry> entries = auditTrail.getEntriesSince(since);
            
            Map<String, Object> response = new HashMap<>();
            response.put("since", since);
            response.put("entries", entries);
            response.put("count", entries.size());
            response.put("timestamp", Instant.now());
            
            return ResponseEntity.ok(response);
        } catch (Exception e) {
            return ResponseEntity.badRequest().build();
        }
    }

    /**
     * Clear audit trail (admin only - use with caution)
     * 
     * DELETE /api/v1/audit
     */
    @DeleteMapping
    public ResponseEntity<Map<String, Object>> clearAuditTrail() {
        logger.warn("Audit trail clear requested");
        
        auditTrail.clear();
        
        Map<String, Object> response = new HashMap<>();
        response.put("message", "Audit trail cleared");
        response.put("timestamp", Instant.now());
        
        return ResponseEntity.ok(response);
    }

    /**
     * Health check for audit service
     * 
     * GET /api/v1/audit/health
     */
    @GetMapping("/health")
    public ResponseEntity<Map<String, Object>> health() {
        List<AuditEntry> entries = auditTrail.getAllEntries();
        
        Map<String, Object> health = new HashMap<>();
        health.put("status", entries.isEmpty() ? "IDLE" : "ACTIVE");
        health.put("entriesStored", entries.size());
        health.put("timestamp", Instant.now());
        
        return ResponseEntity.ok(health);
    }
}
