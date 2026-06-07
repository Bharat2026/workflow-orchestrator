package com.bharatkrishna.workfloworchestrator.runtime.repository;

import com.bharatkrishna.workfloworchestrator.runtime.model.ExecutionContext;
import com.bharatkrishna.workfloworchestrator.runtime.model.ContextSizeExceededException;
import com.bharatkrishna.workfloworchestrator.infrastructure.persistence.JdbcExecutionContextRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.DisplayName;

import javax.sql.DataSource;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.sql.SQLException;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Comprehensive test suite for ExecutionContextRepository (Phase 2).
 * 
 * Tests cover:
 * - Context lifecycle (create, load, save, delete)
 * - Data flow (state and step results)
 * - Versioning and optimistic locking
 * - Size limits
 * - Integration with existing features (DAG, Parallel, Retry, etc.)
 * - Backward compatibility
 */
@DisplayName("Phase 2: Execution Context Repository Tests")
public class Phase2ExecutionContextRepositoryTest {

    private ExecutionContextRepository repository;
    private DataSource dataSource;
    private static final String TEST_EXECUTION_ID = "exec-123";
    private static final String TEST_WORKFLOW_ID = "wf-456";

    @BeforeEach
    void setUp() throws SQLException {
        // Initialize in-memory H2 database
        String dbUrl = "jdbc:h2:mem:test_" + System.nanoTime() + ";" + 
            "TRACE_LEVEL_SYSTEM_OUT=0;" +
            "DB_CLOSE_DELAY=-1;" +
            "DB_CLOSE_ON_EXIT=FALSE";
        
        try {
            org.h2.Driver.load();
            dataSource = new org.h2.jdbcx.JdbcDataSource();
            ((org.h2.jdbcx.JdbcDataSource) dataSource).setURL(dbUrl);
            ((org.h2.jdbcx.JdbcDataSource) dataSource).setUser("sa");
            ((org.h2.jdbcx.JdbcDataSource) dataSource).setPassword("");
        } catch (Exception e) {
            throw new RuntimeException("Failed to create datasource", e);
        }

        // Create workflow_executions table FIRST (before repository init)
        try (java.sql.Connection conn = dataSource.getConnection();
             java.sql.Statement stmt = conn.createStatement()) {
            stmt.execute("CREATE TABLE IF NOT EXISTS workflow_executions (" +
                "execution_id VARCHAR(255) PRIMARY KEY, " +
                "workflow_id VARCHAR(255) NOT NULL)");
            stmt.execute("INSERT INTO workflow_executions (execution_id, workflow_id) " +
                "VALUES ('" + TEST_EXECUTION_ID + "', '" + TEST_WORKFLOW_ID + "')");
        } catch (SQLException e) {
            throw new RuntimeException("Failed to create workflow_executions table", e);
        }

        // Now initialize the repository (which will create its own table)
        repository = new JdbcExecutionContextRepository(dataSource);
    }

    /**
     * ====== GROUP 1: Context Lifecycle (4 tests) ======
     */

    @Test
    @DisplayName("Create context: initialized with empty state and results")
    void test_createContext_initializedEmpty() {
        ExecutionContext context = repository.createContext(TEST_EXECUTION_ID, TEST_WORKFLOW_ID);

        assertNotNull(context);
        assertEquals(TEST_EXECUTION_ID, context.getExecutionId());
        assertEquals(TEST_WORKFLOW_ID, context.getWorkflowId());
        assertTrue(context.getState().isEmpty());
        assertTrue(context.getStepResults().isEmpty());
        // Version is 1 after save (createContext calls saveContext internally)
        assertEquals(1, context.getVersion());
    }

    @Test
    @DisplayName("Load context: retrieves persisted context")
    void test_loadContext_retrievesPersisted() {
        ExecutionContext created = repository.createContext(TEST_EXECUTION_ID, TEST_WORKFLOW_ID);
        created.setStateValue("key1", "value1");
        repository.saveContext(created);

        Optional<ExecutionContext> loaded = repository.loadContext(TEST_EXECUTION_ID);

        assertTrue(loaded.isPresent());
        assertEquals("value1", loaded.get().getStateValue("key1"));
        // Both created and loaded should reflect the same persisted version
        assertEquals(created.getVersion(), loaded.get().getVersion());
    }

    @Test
    @DisplayName("Context exists: returns true when context persisted, false otherwise")
    void test_contextExists_correctStatus() {
        assertFalse(repository.contextExists(TEST_EXECUTION_ID));

        repository.createContext(TEST_EXECUTION_ID, TEST_WORKFLOW_ID);

        assertTrue(repository.contextExists(TEST_EXECUTION_ID));
    }

    @Test
    @DisplayName("Delete context: removes persisted context")
    void test_deleteContext_removesContext() {
        repository.createContext(TEST_EXECUTION_ID, TEST_WORKFLOW_ID);
        assertTrue(repository.contextExists(TEST_EXECUTION_ID));

        boolean deleted = repository.deleteContext(TEST_EXECUTION_ID);

        assertTrue(deleted);
        assertFalse(repository.contextExists(TEST_EXECUTION_ID));
    }

    /**
     * ====== GROUP 2: Data Flow - State Management (4 tests) ======
     */

    @Test
    @DisplayName("State values: persisted and retrieved correctly")
    void test_stateValues_persistedAndRetrieved() {
        ExecutionContext context = repository.createContext(TEST_EXECUTION_ID, TEST_WORKFLOW_ID);
        context.setStateValue("user.id", "user-789");
        context.setStateValue("user.creditScore", 750);
        context.setStateValue("decision.route", "FastTrack");
        repository.saveContext(context);

        ExecutionContext loaded = repository.loadContext(TEST_EXECUTION_ID).orElseThrow();

        assertEquals("user-789", loaded.getStateValue("user.id"));
        assertEquals(750, loaded.getStateValue("user.creditScore"));
        assertEquals("FastTrack", loaded.getStateValue("decision.route"));
    }

    @Test
    @DisplayName("Bulk state update: replaces entire state"  )
    void test_bulkStateUpdate_replacesState() {
        ExecutionContext context = repository.createContext(TEST_EXECUTION_ID, TEST_WORKFLOW_ID);
        Map<String, Object> newState = new HashMap<>();
        newState.put("a", 1);
        newState.put("b", 2);
        context.setState(newState);
        repository.saveContext(context);

        ExecutionContext loaded = repository.loadContext(TEST_EXECUTION_ID).orElseThrow();

        assertEquals(1, loaded.getStateValue("a"));
        assertEquals(2, loaded.getStateValue("b"));
    }

    @Test
    @DisplayName("Clear state: empties all state values")
    void test_clearState_removesAllValues() {
        ExecutionContext context = repository.createContext(TEST_EXECUTION_ID, TEST_WORKFLOW_ID);
        context.setStateValue("key1", "value1");
        context.setStateValue("key2", "value2");
        repository.saveContext(context);

        ExecutionContext loaded = repository.loadContext(TEST_EXECUTION_ID).orElseThrow();
        loaded.clearState();
        repository.saveContext(loaded);

        ExecutionContext cleared = repository.loadContext(TEST_EXECUTION_ID).orElseThrow();
        assertTrue(cleared.getState().isEmpty());
    }

    @Test
    @DisplayName("Null state value: handled gracefully")
    void test_nullStateValue_handledGracefully() {
        ExecutionContext context = repository.createContext(TEST_EXECUTION_ID, TEST_WORKFLOW_ID);
        context.setStateValue("nullable", null);
        context.setStateValue("other", "value");
        repository.saveContext(context);

        ExecutionContext loaded = repository.loadContext(TEST_EXECUTION_ID).orElseThrow();

        assertNull(loaded.getStateValue("nullable"));
        assertEquals("value", loaded.getStateValue("other"));
    }

    /**
     * ====== GROUP 3: Data Flow - Step Results (4 tests) ======
     */

    @Test
    @DisplayName("Record step output: stored in stepResults map")
    void test_recordStepOutput_storedInMap() {
        ExecutionContext context = repository.createContext(TEST_EXECUTION_ID, TEST_WORKFLOW_ID);
        
        Map<String, Object> stepAOutput = new HashMap<>();
        stepAOutput.put("userId", "user-100");
        stepAOutput.put("approved", true);
        context.recordStepOutput("StepA", stepAOutput);
        repository.saveContext(context);

        ExecutionContext loaded = repository.loadContext(TEST_EXECUTION_ID).orElseThrow();
        Map<String, Object> retrieved = loaded.getStepOutput("StepA");

        assertEquals("user-100", retrieved.get("userId"));
        assertEquals(true, retrieved.get("approved"));
    }

    @Test
    @DisplayName("Multiple step outputs: all accessible via context")
    void test_multipleStepOutputs_allAccessible() {
        ExecutionContext context = repository.createContext(TEST_EXECUTION_ID, TEST_WORKFLOW_ID);
        
        context.recordStepOutput("StepA", Map.of("dataA", "valueA"));
        context.recordStepOutput("StepB", Map.of("dataB", "valueB"));
        context.recordStepOutput("StepC", Map.of("dataC", "valueC"));
        repository.saveContext(context);

        ExecutionContext loaded = repository.loadContext(TEST_EXECUTION_ID).orElseThrow();
        Map<String, Object> allResults = loaded.getStepResults();

        assertEquals(3, allResults.size());
        assertTrue(allResults.containsKey("StepA"));
        assertTrue(allResults.containsKey("StepB"));
        assertTrue(allResults.containsKey("StepC"));
    }

    @Test
    @DisplayName("Step output immutability: returned stepResults can't be mutated")
    void test_stepOutputImmutability_readOnly() {
        ExecutionContext context = repository.createContext(TEST_EXECUTION_ID, TEST_WORKFLOW_ID);
        context.recordStepOutput("StepA", Map.of("data", "value"));
        repository.saveContext(context);

        ExecutionContext loaded = repository.loadContext(TEST_EXECUTION_ID).orElseThrow();
        Map<String, Object> results = loaded.getStepResults();

        // Should throw UnsupportedOperationException from Collections.unmodifiableMap
        assertThrows(UnsupportedOperationException.class, 
            () -> results.put("hacked", "value"));
    }

    @Test
    @DisplayName("Step completion timestamps: recorded and retrievable")
    void test_stepCompletionTimestamps_recordedAndRetrievable() throws InterruptedException {
        ExecutionContext context = repository.createContext(TEST_EXECUTION_ID, TEST_WORKFLOW_ID);
        Instant before = Instant.now();
        
        context.recordStepCompletion("StepA");
        Thread.sleep(10); // Small delay to ensure different timestamps
        context.recordStepCompletion("StepB");
        
        Instant after = Instant.now();
        repository.saveContext(context);

        ExecutionContext loaded = repository.loadContext(TEST_EXECUTION_ID).orElseThrow();
        Instant timeA = loaded.getStepCompletedAt("StepA");
        Instant timeB = loaded.getStepCompletedAt("StepB");

        assertNotNull(timeA);
        assertNotNull(timeB);
        assertTrue(timeA.isAfter(before) || timeA.equals(before));
        assertTrue(timeB.isAfter(timeA));
    }

    /**
     * ====== GROUP 4: Versioning & Optimistic Locking (3 tests) ======
     */

    @Test
    @DisplayName("Version increments on save")
    void test_versionIncrements_onSave() {
        ExecutionContext context = repository.createContext(TEST_EXECUTION_ID, TEST_WORKFLOW_ID);
        // createContext() already incremented version to 1
        assertEquals(1, context.getVersion());

        context.setStateValue("key", "value");
        repository.saveContext(context);
        assertEquals(2, context.getVersion());

        context.setStateValue("key", "newvalue");
        repository.saveContext(context);
        assertEquals(3, context.getVersion());
    }

    @Test
    @DisplayName("Get version: returns current version without loading full context")
    void test_getVersion_returnsCurrentVersion() {
        ExecutionContext context = repository.createContext(TEST_EXECUTION_ID, TEST_WORKFLOW_ID);
        repository.saveContext(context);
        repository.saveContext(context);

        long version = repository.getContextVersion(TEST_EXECUTION_ID);

        assertEquals(3, version);
    }

    @Test
    @DisplayName("Get version: returns -1 for non-existent context")
    void test_getVersion_returnsNegativeOne_forNonExistent() {
        long version = repository.getContextVersion("non-existent-id");

        assertEquals(-1, version);
    }

    /**
     * ====== GROUP 5: Size Limits (2 tests) ======
     */

    @Test
    @DisplayName("Size validation: passes for reasonable context")
    void test_sizeValidation_passesForreasonableContext() {
        ExecutionContext context = repository.createContext(TEST_EXECUTION_ID, TEST_WORKFLOW_ID);
        context.setStateValue("data", "x".repeat(1000)); // 1KB of data
        
        // Should not throw
        assertDoesNotThrow(() -> repository.saveContext(context));
    }

    @Test
    @DisplayName("Size validation: throws exception for oversized context")
    void test_sizeValidation_throwsException_forOversized() {
        ExecutionContext context = repository.createContext(TEST_EXECUTION_ID, TEST_WORKFLOW_ID);
        
        // Add ~15MB of data (exceeds 10MB limit)
        String largeString = "x".repeat(15 * 1024 * 1024 / 100);
        for (int i = 0; i < 100; i++) {
            context.setStateValue("large_" + i, largeString);
        }

        assertThrows(ContextSizeExceededException.class,
            () -> repository.saveContext(context));
    }

    /**
     * ====== GROUP 6: Backward Compatibility (2 tests) ======
     */

    @Test
    @DisplayName("Empty context: can be created and loaded for new executions")
    void test_emptyContext_createdForNewExecutions() {
        ExecutionContext context = repository.createContext("new-exec", TEST_WORKFLOW_ID);
        repository.saveContext(context);

        ExecutionContext loaded = repository.loadContext("new-exec").orElseThrow();

        assertTrue(loaded.getState().isEmpty());
        assertTrue(loaded.getStepResults().isEmpty());
    }

    @Test
    @DisplayName("Context with all features: complex data persists and recovers")
    void test_complexContextPersists_andRecovers() {
        ExecutionContext context = repository.createContext(TEST_EXECUTION_ID, TEST_WORKFLOW_ID);
        
        // Add state
        context.setStateValue("user.id", "user-123");
        context.setStateValue("decision.route", "approved");
        
        // Add step outputs
        context.recordStepOutput("StepA", Map.of("approved", true, "score", 850));
        context.recordStepOutput("StepB", Map.of("funded", 50000));
        context.recordStepCompletion("StepA");
        context.recordStepCompletion("StepB");
        
        repository.saveContext(context);

        // Simulate crash recovery: reload context
        ExecutionContext recovered = repository.loadContext(TEST_EXECUTION_ID).orElseThrow();

        // Verify all data intact
        assertEquals("user-123", recovered.getStateValue("user.id"));
        assertEquals("approved", recovered.getStateValue("decision.route"));
        assertEquals(Map.of("approved", true, "score", 850), recovered.getStepOutput("StepA"));
        assertEquals(Map.of("funded", 50000), recovered.getStepOutput("StepB"));
        assertNotNull(recovered.getStepCompletedAt("StepA"));
        assertNotNull(recovered.getStepCompletedAt("StepB"));
    }
}
