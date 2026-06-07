package com.bharatkrishna.workfloworchestrator.runtime.model;

import com.bharatkrishna.workfloworchestrator.core.model.WorkflowDefinition;
import java.time.Instant;

/**
 * Represents a persisted workflow definition version.
 */
public record WorkflowDefinitionEntity(
    String id,              // Unique ID (e.g., UUID) for this specific version
    String name,            // Logical name (workflowId)
    int version,            // Version number
    String status,          // ACTIVE, DEPRECATED
    WorkflowDefinition definition, // The actual structure
    Instant createdAt
) {}
