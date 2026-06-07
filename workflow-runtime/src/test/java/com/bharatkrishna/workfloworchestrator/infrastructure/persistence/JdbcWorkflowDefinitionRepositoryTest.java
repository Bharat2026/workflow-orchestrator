package com.bharatkrishna.workfloworchestrator.infrastructure.persistence;

import com.bharatkrishna.workfloworchestrator.core.model.StepTransition;
import com.bharatkrishna.workfloworchestrator.core.model.TransitionCondition;
import com.bharatkrishna.workfloworchestrator.core.model.WorkflowDefinition;
import com.bharatkrishna.workfloworchestrator.core.model.WorkflowStep;
import com.bharatkrishna.workfloworchestrator.core.model.enums.StepType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

class JdbcWorkflowDefinitionRepositoryTest {

    private static final String DB_URL = "jdbc:h2:mem:test_def_repo_db;DB_CLOSE_DELAY=-1";
    private JdbcWorkflowDefinitionRepository repository;

    @BeforeEach
    void setUp() {
        repository = new JdbcWorkflowDefinitionRepository(DB_URL, "sa", "");
        cleanupDatabase();
    }

    private void cleanupDatabase() {
        try (Connection conn = DriverManager.getConnection(DB_URL, "sa", "");
             Statement stmt = conn.createStatement()) {
            stmt.execute("DELETE FROM workflow_definitions");
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
    }

    private WorkflowDefinition createDefinition(String name, int version) {
        WorkflowStep step = new WorkflowStep("step1", "Step 1", StepType.START, Map.of(), Collections.emptyList());
        return new WorkflowDefinition(
                name,
                version,
                List.of(step),
                Collections.emptyList(),
                "step1"
        );
    }

    @Test
    void saveAndFindByNameAndVersion() {
        WorkflowDefinition def = createDefinition("test-workflow", 1);
        repository.save(def);

        Optional<WorkflowDefinition> found = repository.findByNameAndVersion("test-workflow", 1);
        assertTrue(found.isPresent());
        assertEquals("test-workflow", found.get().getName());
        assertEquals(1, found.get().getVersion());
        assertEquals("step1", found.get().getStartStepId());
    }

    @Test
    void findLatestActive() {
        WorkflowDefinition v1 = createDefinition("test-workflow", 1);
        WorkflowDefinition v2 = createDefinition("test-workflow", 2);
        
        repository.save(v1);
        repository.save(v2);

        Optional<WorkflowDefinition> latest = repository.findLatestActive("test-workflow");
        assertTrue(latest.isPresent());
        assertEquals(2, latest.get().getVersion());
    }

    @Test
    void findAllVersions() {
        WorkflowDefinition v1 = createDefinition("test-workflow", 1);
        WorkflowDefinition v2 = createDefinition("test-workflow", 2);
        WorkflowDefinition other = createDefinition("other-workflow", 1);
        
        repository.save(v1);
        repository.save(v2);
        repository.save(other);

        List<WorkflowDefinition> versions = repository.findAllVersions("test-workflow");
        assertEquals(2, versions.size());
        // Should be ordered by version DESC
        assertEquals(2, versions.get(0).getVersion());
        assertEquals(1, versions.get(1).getVersion());
    }
}
