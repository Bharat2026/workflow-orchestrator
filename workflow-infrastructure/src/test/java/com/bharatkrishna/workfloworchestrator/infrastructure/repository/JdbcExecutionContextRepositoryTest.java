package com.bharatkrishna.workfloworchestrator.infrastructure.repository;

import com.bharatkrishna.workfloworchestrator.core.context.ExecutionContextRepository;
import com.bharatkrishna.workfloworchestrator.core.context.OptimisticLockException;
import com.bharatkrishna.workfloworchestrator.core.context.WorkflowContext;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.Statement;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("JdbcExecutionContextRepository - Integration Tests")
public class JdbcExecutionContextRepositoryTest {

    private ExecutionContextRepository repository;
    private Connection connection;

    @BeforeEach
    void setUp(@TempDir Path tempDir) throws Exception {
        // Use H2 in-memory database for testing
        String dbUrl = "jdbc:h2:mem:test_" + System.nanoTime();
        connection = DriverManager.getConnection(dbUrl);

        // Create schema
        try (Statement stmt = connection.createStatement()) {
            stmt.execute(
                "CREATE TABLE workflow_context (" +
                "    execution_id VARCHAR(255) PRIMARY KEY," +
                "    context_json LONGTEXT NOT NULL," +
                "    context_version BIGINT NOT NULL DEFAULT 0," +
                "    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP," +
                "    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP" +
                ")"
            );
        }

        // Create repository with in-memory datasource
        org.h2.jdbcx.JdbcDataSource dataSource = new org.h2.jdbcx.JdbcDataSource();
        dataSource.setURL(dbUrl);
        repository = new JdbcExecutionContextRepository(dataSource);
    }

    @AfterEach
    void tearDown() throws Exception {
        if (connection != null && !connection.isClosed()) {
            connection.close();
        }
    }

    @Test
    @DisplayName("Save new context")
    void testSaveNewContext() {
        WorkflowContext context = new WorkflowContext.Builder()
            .executionId("exec-123")
            .build();

        context.setStateValue("userId", "user-456");
        context.setStepOutput("StepA", Map.of("status", "SUCCESS"));

        repository.saveContext(context);

        // Verify saved
        WorkflowContext loaded = repository.getContext("exec-123");
        assertNotNull(loaded);
        assertEquals("user-456", loaded.getStateValue("userId"));
        assertEquals(Map.of("status", "SUCCESS"), loaded.getStepOutput("StepA"));
        assertEquals(0, loaded.getVersion());
    }

    @Test
    @DisplayName("Update existing context")
    void testUpdateExistingContext() {
        // Create and save initial
        WorkflowContext context = new WorkflowContext.Builder()
            .executionId("exec-123")
            .build();
        context.setStateValue("key1", "value1");
        repository.saveContext(context);

        // Load, modify, save
        WorkflowContext loaded = repository.getContext("exec-123");
        loaded.setStateValue("key2", "value2");
        repository.saveContext(loaded);

        // Verify
        WorkflowContext reloaded = repository.getContext("exec-123");
        assertEquals("value1", reloaded.getStateValue("key1"));
        assertEquals("value2", reloaded.getStateValue("key2"));
        assertEquals(1, reloaded.getVersion());
    }

    @Test
    @DisplayName("Optimistic locking - version mismatch")
    void testOptimisticLockingVersionMismatch() {
        // Save initial context
        WorkflowContext context1 = new WorkflowContext.Builder()
            .executionId("exec-123")
            .build();
        context1.setStateValue("key1", "value1");
        repository.saveContext(context1);

        // Load context
        WorkflowContext loaded1 = repository.getContext("exec-123");
        assertEquals(0, loaded1.getVersion());

        // Simulate concurrent modification: 
        // Load again (fresh copy)
        WorkflowContext loaded2 = repository.getContext("exec-123");
        loaded2.setStateValue("key2", "concurrent");
        repository.saveContext(loaded2); // Updates version to 1

        // Now try to update loaded1 (still has version 0)
        loaded1.setStateValue("key3", "value3");
        
        // Should throw OptimisticLockException
        assertThrows(OptimisticLockException.class, () -> {
            repository.saveContext(loaded1);
        });
    }

    @Test
    @DisplayName("Delete context")
    void testDeleteContext() {
        WorkflowContext context = new WorkflowContext.Builder()
            .executionId("exec-123")
            .build();
        repository.saveContext(context);

        assertTrue(repository.contextExists("exec-123"));

        repository.deleteContext("exec-123");

        assertFalse(repository.contextExists("exec-123"));
        assertNull(repository.getContext("exec-123"));
    }

    @Test
    @DisplayName("Get non-existent context returns null")
    void testGetNonExistentContextReturnsNull() {
        WorkflowContext context = repository.getContext("nonexistent-123");
        assertNull(context);
    }

    @Test
    @DisplayName("Context exists check")
    void testContextExistsCheck() {
        assertFalse(repository.contextExists("exec-123"));

        WorkflowContext context = new WorkflowContext.Builder()
            .executionId("exec-123")
            .build();
        repository.saveContext(context);

        assertTrue(repository.contextExists("exec-123"));
    }

    @Test
    @DisplayName("Serialize and deserialize complex data structures")
    void testSerializeDeserializeComplexData() {
        WorkflowContext context = new WorkflowContext.Builder()
            .executionId("exec-123")
            .build();

        // Complex nested structure
        // Note: Use List instead of array for roles, as Jackson converts arrays to lists during deserialization
        Map<String, Object> complexData = Map.of(
            "user", Map.of(
                "id", "user-456",
                "email", "user@example.com",
                "roles", List.of("admin", "user")
            ),
            "order", Map.of(
                "id", "order-789",
                "amount", 5000.50,
                "items", 3
            ),
            "approved", true,
            "approvalTime", "2026-03-22T10:15:30Z"
        );

        context.setStateValue("workflow_data", complexData);
        repository.saveContext(context);

        // Load and verify
        WorkflowContext loaded = repository.getContext("exec-123");
        assertEquals(complexData, loaded.getStateValue("workflow_data"));
    }

    @Test
    @DisplayName("Multiple step outputs persisted correctly")
    void testMultipleStepOutputsPersisted() {
        WorkflowContext context = new WorkflowContext.Builder()
            .executionId("exec-123")
            .build();

        context.setStepOutput("StepA", Map.of("result", "A", "status", "SUCCESS"));
        context.setStepOutput("StepB", Map.of("result", "B", "status", "SUCCESS"));
        context.setStepOutput("StepC", Map.of("result", "C", "status", "FAILED", "error", "timeout"));

        repository.saveContext(context);

        WorkflowContext loaded = repository.getContext("exec-123");
        assertEquals(3, loaded.getStepResults().size());
        assertEquals(Map.of("result", "A", "status", "SUCCESS"), loaded.getStepOutput("StepA"));
        assertEquals(Map.of("result", "B", "status", "SUCCESS"), loaded.getStepOutput("StepB"));
        assertEquals(Map.of("result", "C", "status", "FAILED", "error", "timeout"), loaded.getStepOutput("StepC"));
    }

    @Test
    @DisplayName("Version increments on each save")
    void testVersionIncrementsOnEachSave() {
        WorkflowContext context = new WorkflowContext.Builder()
            .executionId("exec-123")
            .build();

        // Initial save
        repository.saveContext(context);
        WorkflowContext v0 = repository.getContext("exec-123");
        assertEquals(0, v0.getVersion());

        // First update
        v0.setStateValue("key1", "value1");
        repository.saveContext(v0);
        WorkflowContext v1 = repository.getContext("exec-123");
        assertEquals(1, v1.getVersion());

        // Second update
        v1.setStateValue("key2", "value2");
        repository.saveContext(v1);
        WorkflowContext v2 = repository.getContext("exec-123");
        assertEquals(2, v2.getVersion());
    }

    @Test
    @DisplayName("OptimisticLockException has correct details")
    void testOptimisticLockExceptionDetails() {
        WorkflowContext context = new WorkflowContext.Builder()
            .executionId("exec-123")
            .build();
        repository.saveContext(context);

        WorkflowContext loaded1 = repository.getContext("exec-123");
        WorkflowContext loaded2 = repository.getContext("exec-123");

        // Increment version of loaded2
        loaded2.setStateValue("key", "value");
        repository.saveContext(loaded2);

        // Try to save loaded1 (stale version)
        OptimisticLockException ex = assertThrows(OptimisticLockException.class, () -> {
            loaded1.setStateValue("other", "data");
            repository.saveContext(loaded1);
        });

        assertEquals("exec-123", ex.getExecutionId());
        assertEquals(0, ex.getExpectedVersion());
        assertEquals(1, ex.getActualVersion());
    }

    @Test
    @DisplayName("Concurrent updates with retry scenario")
    void testConcurrentUpdatesWithRetry() {
        // Initial state
        WorkflowContext initial = new WorkflowContext.Builder()
            .executionId("exec-123")
            .build();
        repository.saveContext(initial);

        // Thread 1: Load and try to update
        WorkflowContext thread1 = repository.getContext("exec-123");
        
        // Thread 2: Load and update successfully
        WorkflowContext thread2 = repository.getContext("exec-123");
        thread2.setStateValue("key2", "value2");
        repository.saveContext(thread2);

        // Thread 1: Try to update (should fail first time)
        thread1.setStateValue("key1", "value1");
        final WorkflowContext thread1FailedAttempt = thread1;
        assertThrows(OptimisticLockException.class, () -> {
            repository.saveContext(thread1FailedAttempt);
        });

        // Thread 1: Retry with fresh load
        thread1 = repository.getContext("exec-123");
        thread1.setStateValue("key1", "value1");
        repository.saveContext(thread1); // Should succeed

        // Verify both updates are present
        WorkflowContext final_state = repository.getContext("exec-123");
        assertEquals("value1", final_state.getStateValue("key1"));
        assertEquals("value2", final_state.getStateValue("key2"));
        assertEquals(2, final_state.getVersion());
    }

    @Test
    @DisplayName("Empty context can be saved and retrieved")
    void testEmptyContextSaveAndRetrieve() {
        WorkflowContext context = new WorkflowContext.Builder()
            .executionId("exec-empty")
            .build();

        repository.saveContext(context);

        WorkflowContext loaded = repository.getContext("exec-empty");
        assertNotNull(loaded);
        assertEquals("exec-empty", loaded.getExecutionId());
        assertTrue(loaded.getState().isEmpty());
        assertTrue(loaded.getStepResults().isEmpty());
    }

    @Test
    @DisplayName("Timestamps preserved on load")
    void testTimestampsPreservedOnLoad() {
        WorkflowContext context = new WorkflowContext.Builder()
            .executionId("exec-123")
            .build();

        context.setStepOutput("StepA", Map.of("result", "A"));
        context.setStepOutput("StepB", Map.of("result", "B"));

        repository.saveContext(context);

        WorkflowContext loaded = repository.getContext("exec-123");
        assertEquals(2, loaded.getTimestamps().size());
        assertNotNull(loaded.getTimestamps().get("StepA"));
        assertNotNull(loaded.getTimestamps().get("StepB"));
    }
}
