package com.bharatkrishna.workfloworchestrator.infrastructure.persistence;

import com.bharatkrishna.workfloworchestrator.core.exception.OptimisticLockingFailureException;
import com.bharatkrishna.workfloworchestrator.core.model.enums.WorkflowStatus;
import com.bharatkrishna.workfloworchestrator.runtime.model.WorkflowExecution;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.File;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.time.Instant;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

public class OptimisticLockingTest {

    private JdbcExecutionRepository repository;
    private String dbPath = "./test_workflow_db_locking";
    private String connectionUrl = "jdbc:h2:" + dbPath + ";DB_CLOSE_DELAY=-1";

    @BeforeEach
    void setUp() {
        repository = new JdbcExecutionRepository(connectionUrl, "sa", "");
    }

    @AfterEach
    void tearDown() throws SQLException {
        try (Connection conn = DriverManager.getConnection(connectionUrl, "sa", "")) {
            conn.createStatement().execute("DROP ALL OBJECTS");
        }
        // cleanup file
        new File(dbPath + ".mv.db").delete();
    }

    @Test
    void save_incrementsVersion() {
        WorkflowExecution execution = new WorkflowExecution("wf-1", 1, "step-1");
        repository.saveWorkflowExecution(execution);

        assertEquals(0, execution.getEntityVersion());

        // First update
        execution.setStatus(WorkflowStatus.RUNNING);
        repository.saveWorkflowExecution(execution);
        
        assertEquals(1, execution.getEntityVersion());
        
        Optional<WorkflowExecution> fetched = repository.findWorkflowExecution(execution.getExecutionId());
        assertTrue(fetched.isPresent());
        assertEquals(1, fetched.get().getEntityVersion());
    }

    @Test
    void concurrentUpdate_throwsOptimisticLockingException() {
        // 1. Create and save initial execution
        WorkflowExecution execution = new WorkflowExecution("wf-concurrent", 1, "step-1");
        repository.saveWorkflowExecution(execution);
        
        // 2. Simulate User A fetching the execution
        WorkflowExecution userACopy = repository.findWorkflowExecution(execution.getExecutionId()).get();
        assertEquals(0, userACopy.getEntityVersion());
        
        // 3. Simulate User B fetching the execution
        WorkflowExecution userBCopy = repository.findWorkflowExecution(execution.getExecutionId()).get();
        assertEquals(0, userBCopy.getEntityVersion());
        
        // 4. User A updates first -> Success
        userACopy.setStatus(WorkflowStatus.RUNNING);
        repository.saveWorkflowExecution(userACopy);
        assertEquals(1, userACopy.getEntityVersion());
        
        // 5. User B tries to update using stale version (0) -> Fail
        userBCopy.setStatus(WorkflowStatus.COMPLETED);
        
        assertThrows(OptimisticLockingFailureException.class, () -> {
            repository.saveWorkflowExecution(userBCopy);
        });
        
        // 6. Verify DB state reflects User A's change
        WorkflowExecution finalState = repository.findWorkflowExecution(execution.getExecutionId()).get();
        assertEquals(WorkflowStatus.RUNNING, finalState.getStatus());
        assertEquals(1, finalState.getEntityVersion());
    }
}
