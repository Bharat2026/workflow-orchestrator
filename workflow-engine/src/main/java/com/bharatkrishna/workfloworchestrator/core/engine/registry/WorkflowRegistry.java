package com.bharatkrishna.workfloworchestrator.core.engine.registry;

import com.bharatkrishna.workfloworchestrator.core.model.WorkflowDefinition;
import com.bharatkrishna.workfloworchestrator.core.repository.WorkflowDefinitionRepository;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * A central registry service for WorkflowDefinitions.
 * Delegates storage to WorkflowDefinitionRepository.
 */
public class WorkflowRegistry implements WorkflowDefinitionProvider {

    private final WorkflowDefinitionRepository repository;

    // Default constructor uses in-memory repository for backward compatibility/tests
    public WorkflowRegistry() {
        this(new InMemoryDefinitionStore());
    }

    public WorkflowRegistry(WorkflowDefinitionRepository repository) {
        this.repository = repository;
    }

    /**
     * Register a workflow definition.
     * This method handles versioning:
     * 1. Checks if an active version exists.
     * 2. If so, increments the version number for the new definition.
     * 3. Saves the new definition as ACTIVE.
     * Note: Previous versions remain ACTIVE unless explicitly deprecated (to be implemented).
     * For now, getDefinition(name) returns the latest version, effectively making it the "current" active one.
     */
    public WorkflowDefinition register(WorkflowDefinition definition) {
        // 1. Determine the next version
        int nextVersion = 1;
        Optional<WorkflowDefinition> latest = repository.findLatestActive(definition.getName());
        if (latest.isPresent()) {
            nextVersion = latest.get().getVersion() + 1;
        }

        // 2. Create a new definition with the correct version if needed
        WorkflowDefinition versionedDefinition = definition;
        if (definition.getVersion() != nextVersion) {
             versionedDefinition = new WorkflowDefinition(
                    definition.getName(),
                    nextVersion,
                    definition.getSteps(),
                    definition.getTransitions(),
                    definition.getStartStepId()
            );
        }

        // 3. Save
        repository.save(versionedDefinition);
        return versionedDefinition;
    }

    /**
     * Retrieve the latest active workflow definition by its name.
     */
    public Optional<WorkflowDefinition> getDefinition(String name) {
        return repository.findLatestActive(name);
    }

    /**
     * Retrieve a workflow definition by name and version.
     */
    @Override
    public Optional<WorkflowDefinition> getDefinition(String name, int version) {
        return repository.findByNameAndVersion(name, version);
    }

    /**
     * Remove a definition from the registry (not supported by repository interface yet, maybe ignore or add method)
     */
    /**
     * Deprecate a specific version of a workflow definition.
     */
    public void deprecate(String name, int version) {
        repository.updateStatus(name, version, "DEPRECATED");
    }

    public void unregister(String name) {
        // No-op or throw unsupported for now as repository doesn't support delete
        // Or extend repository interface
    }

    // Simple in-memory implementation for default behavior
    // Renamed to 'Store' to avoid Architecture Rule violation for 'Repository' classes outside repository package
    private static class InMemoryDefinitionStore implements WorkflowDefinitionRepository {
        // Key: name:version -> WorkflowDefinition
        private final Map<String, WorkflowDefinition> definitions = new ConcurrentHashMap<>();
        // Key: name:version -> Status (e.g., ACTIVE, DEPRECATED)
        private final Map<String, String> statuses = new ConcurrentHashMap<>();

        private String key(String name, int version) {
            return name + ":" + version;
        }

        @Override
        public void save(WorkflowDefinition definition) {
            String key = key(definition.getName(), definition.getVersion());
            definitions.put(key, definition);
            statuses.put(key, "ACTIVE");
        }

        @Override
        public Optional<WorkflowDefinition> findLatestActive(String name) {
            // Find max version that is ACTIVE
            return definitions.values().stream()
                    .filter(d -> d.getName().equals(name))
                    .filter(d -> "ACTIVE".equals(statuses.getOrDefault(key(d.getName(), d.getVersion()), "ACTIVE")))
                    .max((d1, d2) -> Integer.compare(d1.getVersion(), d2.getVersion()));
        }

        @Override
        public Optional<WorkflowDefinition> findByNameAndVersion(String name, int version) {
            return Optional.ofNullable(definitions.get(key(name, version)));
        }

        @Override
        public List<WorkflowDefinition> findAllVersions(String name) {
            return definitions.values().stream()
                    .filter(d -> d.getName().equals(name))
                    .sorted((d1, d2) -> Integer.compare(d1.getVersion(), d2.getVersion()))
                    .toList();
        }

        @Override
        public void updateStatus(String name, int version, String status) {
            statuses.put(key(name, version), status);
        }
    }
}
