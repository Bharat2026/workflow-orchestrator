package com.bharatkrishna.workfloworchestrator.infrastructure.persistence;

import com.bharatkrishna.workfloworchestrator.core.model.enums.WorkflowStatus;
import com.bharatkrishna.workfloworchestrator.runtime.model.WorkflowExecution;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

public class RepositoryLockingTest {

    private JdbcExecutionRepository repository;

    @BeforeEach
    void setUp() {
        repository = new JdbcExecutionRepository("jdbc:h2:mem:testdb;DB_CLOSE_DELAY=-1", "sa", "");
        // Clean up
        repository.executeInTransaction(() -> {
            try {
                // Use the repository's connection implicitly via executeInTransaction
                // But executeInTransaction takes Runnable.
                // We can't easily access connection inside unless we use executeTransactional with SqlAction.
                // But that method is private.
                // So we rely on creating a new connection to clear DB or assume separate test DBs if run in parallel.
                // Since tests run sequentially usually, or we can use unique DB name per test.
                // But here I'll try to clear using raw JDBC connection.
                try (java.sql.Connection conn = java.sql.DriverManager.getConnection("jdbc:h2:mem:testdb;DB_CLOSE_DELAY=-1", "sa", "")) {
                    try (java.sql.Statement stmt = conn.createStatement()) {
                        stmt.execute("DELETE FROM workflow_executions");
                        stmt.execute("DELETE FROM step_executions");
                    }
                }
            } catch (Exception e) {
                e.printStackTrace();
            }
        });
    }

    @Test
    void testPollAndLock() {
        // Create a running execution
        WorkflowExecution execution = new WorkflowExecution("wf1", 1, "step1");
        execution.setStatus(WorkflowStatus.RUNNING);
        repository.saveWorkflowExecution(execution);

        // Poll
        Optional<WorkflowExecution> lockedOpt = repository.pollAndLockNextExecution("worker1", Duration.ofMinutes(1));
        assertTrue(lockedOpt.isPresent());
        WorkflowExecution locked = lockedOpt.get();
        assertEquals(execution.getExecutionId(), locked.getExecutionId());
        assertEquals("worker1", locked.getLockedBy());
        assertEquals(WorkflowStatus.IN_PROGRESS, locked.getStatus());
        assertNotNull(locked.getLockExpiration());
        assertTrue(locked.getLockExpiration().isAfter(Instant.now()));

        // Try to poll again with another worker
        Optional<WorkflowExecution> lockedOpt2 = repository.pollAndLockNextExecution("worker2", Duration.ofMinutes(1));
        assertFalse(lockedOpt2.isPresent());
    }

    @Test
    void testPollExpiredLock() {
        // Create an execution locked by worker1 but expired
        WorkflowExecution execution = new WorkflowExecution("wf1", 1, "step1");
        execution.setStatus(WorkflowStatus.IN_PROGRESS);
        execution.setLockedBy("worker1");
        execution.setLockExpiration(Instant.now().minus(Duration.ofMinutes(1))); // Expired
        repository.saveWorkflowExecution(execution);

        // Poll with worker2
        Optional<WorkflowExecution> lockedOpt = repository.pollAndLockNextExecution("worker2", Duration.ofMinutes(1));
        assertTrue(lockedOpt.isPresent());
        WorkflowExecution locked = lockedOpt.get();
        assertEquals(execution.getExecutionId(), locked.getExecutionId());
        assertEquals("worker2", locked.getLockedBy()); // worker2 took over
        assertEquals(WorkflowStatus.IN_PROGRESS, locked.getStatus());
        assertTrue(locked.getLockExpiration().isAfter(Instant.now()));
    }
    
    @Test
    void testPollCreatedExecution() {
        // Create a CREATED execution
        WorkflowExecution execution = new WorkflowExecution("wf1", 1, "step1");
        // Status is CREATED by default
        repository.saveWorkflowExecution(execution);
        
        // Poll
        Optional<WorkflowExecution> lockedOpt = repository.pollAndLockNextExecution("worker1", Duration.ofMinutes(1));
        assertTrue(lockedOpt.isPresent());
        WorkflowExecution locked = lockedOpt.get();
        assertEquals(execution.getExecutionId(), locked.getExecutionId());
        assertEquals(WorkflowStatus.IN_PROGRESS, locked.getStatus());
    }
}
