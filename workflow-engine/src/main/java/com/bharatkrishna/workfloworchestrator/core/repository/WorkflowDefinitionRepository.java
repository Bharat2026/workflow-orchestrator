package com.bharatkrishna.workfloworchestrator.core.repository;

import com.bharatkrishna.workfloworchestrator.core.model.WorkflowDefinition;
import java.util.Optional;
import java.util.List;

public interface WorkflowDefinitionRepository {
    void save(WorkflowDefinition definition);
    Optional<WorkflowDefinition> findByNameAndVersion(String name, int version);
    Optional<WorkflowDefinition> findLatestActive(String name);
    List<WorkflowDefinition> findAllVersions(String name);
    void updateStatus(String name, int version, String status);
}
