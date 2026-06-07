package com.bharatkrishna.workfloworchestrator.runtime.repository;

import com.bharatkrishna.workfloworchestrator.runtime.model.WorkflowDefinitionEntity;
import java.util.Optional;
import java.util.List;

public interface WorkflowDefinitionRepository {
    void save(WorkflowDefinitionEntity entity);
    Optional<WorkflowDefinitionEntity> findById(String id);
    Optional<WorkflowDefinitionEntity> findByNameAndVersion(String name, int version);
    Optional<WorkflowDefinitionEntity> findLatestActive(String name);
    List<WorkflowDefinitionEntity> findAllVersions(String name);
}
