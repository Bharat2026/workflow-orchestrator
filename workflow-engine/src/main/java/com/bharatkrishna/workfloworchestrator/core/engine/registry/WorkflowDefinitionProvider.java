package com.bharatkrishna.workfloworchestrator.core.engine.registry;

import com.bharatkrishna.workfloworchestrator.core.model.WorkflowDefinition;
import java.util.Optional;

/**
 * Interface for retrieving workflow definitions.
 * Decouples the engine from how definitions are stored (In-Memory vs DB).
 */
public interface WorkflowDefinitionProvider {
    Optional<WorkflowDefinition> getDefinition(String workflowId, int version);
}
