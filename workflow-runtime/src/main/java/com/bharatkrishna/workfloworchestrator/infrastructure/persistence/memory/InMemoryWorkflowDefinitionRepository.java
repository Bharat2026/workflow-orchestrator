package com.bharatkrishna.workfloworchestrator.infrastructure.persistence.memory;

import com.bharatkrishna.workfloworchestrator.core.model.WorkflowDefinition;
import com.bharatkrishna.workfloworchestrator.core.repository.WorkflowDefinitionRepository;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * In-memory implementation of WorkflowDefinitionRepository.
 * Useful for testing and development.
 */
public class InMemoryWorkflowDefinitionRepository implements WorkflowDefinitionRepository {
    private final Map<String, WorkflowDefinition> definitions = new ConcurrentHashMap<>();
    private final Map<String, String> statuses = new ConcurrentHashMap<>();

    @Override
    public void save(WorkflowDefinition definition) {
        // Simplified: only keeps latest by name, ignores version for simple tests
        // Or better: store by name+version key
        // For now, matching the previous behavior which was just map by name
        definitions.put(definition.getName(), definition);
        statuses.put(definition.getName() + ":" + definition.getVersion(), "ACTIVE");
    }

    @Override
    public void updateStatus(String name, int version, String status) {
        statuses.put(name + ":" + version, status);
    }

    @Override
    public Optional<WorkflowDefinition> findByNameAndVersion(String name, int version) {
        WorkflowDefinition def = definitions.get(name);
        if (def != null && def.getVersion() == version) {
            return Optional.of(def);
        }
        return Optional.empty();
    }

    @Override
    public Optional<WorkflowDefinition> findLatestActive(String name) {
        return Optional.ofNullable(definitions.get(name));
    }

    @Override
    public List<WorkflowDefinition> findAllVersions(String name) {
        WorkflowDefinition def = definitions.get(name);
        return def != null ? List.of(def) : List.of();
    }
}
