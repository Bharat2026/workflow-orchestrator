package com.bharatkrishna.workfloworchestrator.infrastructure.persistence;

import com.bharatkrishna.workfloworchestrator.core.engine.registry.WorkflowDefinitionProvider;
import com.bharatkrishna.workfloworchestrator.core.model.WorkflowDefinition;
import com.bharatkrishna.workfloworchestrator.runtime.model.WorkflowDefinitionEntity;
import com.bharatkrishna.workfloworchestrator.runtime.repository.WorkflowDefinitionRepository;

import java.util.Optional;

public class JdbcWorkflowDefinitionProvider implements WorkflowDefinitionProvider {

    private final WorkflowDefinitionRepository repository;

    public JdbcWorkflowDefinitionProvider(WorkflowDefinitionRepository repository) {
        this.repository = repository;
    }

    @Override
    public Optional<WorkflowDefinition> getDefinition(String workflowId, int version) {
        return repository.findByNameAndVersion(workflowId, version)
                .map(WorkflowDefinitionEntity::definition);
    }
}
