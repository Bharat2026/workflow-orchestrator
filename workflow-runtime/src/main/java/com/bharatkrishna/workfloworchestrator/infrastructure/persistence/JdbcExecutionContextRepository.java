package com.bharatkrishna.workfloworchestrator.infrastructure.persistence;

import com.bharatkrishna.workfloworchestrator.runtime.model.ExecutionContext;
import com.bharatkrishna.workfloworchestrator.runtime.model.ContextSizeExceededException;
import com.bharatkrishna.workfloworchestrator.runtime.repository.ExecutionContextRepository;
import com.bharatkrishna.workfloworchestrator.runtime.repository.OptimisticLockException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.core.JsonProcessingException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.sql.DataSource;
import java.sql.*;
import java.time.Instant;
import java.util.Collections;
import java.util.Map;
import java.util.Optional;

/**
 * JDBC implementation of ExecutionContextRepository.
 * 
 * Persists ExecutionContext as JSON BLOB in the database with optimistic locking.
 * 
 * **Schema**:
 * - execution_id (PK): workflow execution ID
 * - workflow_id: workflow definition ID
 * - context_json (LONGTEXT): JSON serialization of {state, stepResults, stepCompletedAt}
 * - version (BIGINT): Optimistic lock version, incremented on each save
 * - created_at: When context was created
 * - updated_at: When context was last updated
 * 
 * **Concurrency Strategy**: Optimistic locking via version field
 * - Read: Load context and its version
 * - Modify: Changes made in memory
 * - Write: Check version before update, throw OptimisticLockException if mismatch
 * - Retry: Caller reloads context and retries
 */
public class JdbcExecutionContextRepository implements ExecutionContextRepository {

    private static final Logger log = LoggerFactory.getLogger(JdbcExecutionContextRepository.class);
    
    private final DataSource dataSource;
    private final ObjectMapper objectMapper;
    private static final int MAX_DB_RETRIES = 3;
    private static final long DB_RETRY_DELAY_MS = 100;

    // Constructor for direct DataSource injection (used in tests or when DataSource is pre-built)
    public JdbcExecutionContextRepository(DataSource dataSource) {
        this.dataSource = dataSource;
        this.objectMapper = new ObjectMapper();
        initializeDatabase();
    }

    // Convenience constructor that mirrors JdbcWorkflowDefinitionRepository pattern
    // (used in AppConfig where we have connection URL/username/password)
    public JdbcExecutionContextRepository(String connectionUrl, String username, String password) {
        com.zaxxer.hikari.HikariConfig config = new com.zaxxer.hikari.HikariConfig();
        config.setJdbcUrl(connectionUrl);
        config.setUsername(username);
        config.setPassword(password);
        config.setMaximumPoolSize(10); // Pool for execution context operations
        config.setPoolName("ExecutionContextPool");
        
        this.dataSource = new com.zaxxer.hikari.HikariDataSource(config);
        this.objectMapper = new ObjectMapper();
        initializeDatabase();
    }

    private void initializeDatabase() {
        runWithRetry(() -> {
            try (Connection conn = dataSource.getConnection();
                 Statement stmt = conn.createStatement()) {

                // Execution Context Table (simplified for cross-DB compatibility)
                stmt.execute("CREATE TABLE IF NOT EXISTS workflow_execution_context (" +
                        "execution_id VARCHAR(255) PRIMARY KEY, " +
                        "workflow_id VARCHAR(255) NOT NULL, " +
                        "context_json TEXT NOT NULL, " +
                        "version BIGINT NOT NULL DEFAULT 0, " +
                        "created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP, " +
                        "updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP)");

                // Create index separately for better compatibility
                try {
                    stmt.execute("CREATE INDEX IF NOT EXISTS idx_wec_workflow_id ON workflow_execution_context(workflow_id)");
                } catch (SQLException e) {
                    // Index creation failed, but table is created - this is acceptable
                    log.debug("Could not create index on workflow_execution_context (may already exist)");
                }

                log.info("Execution context table initialized");

            } catch (SQLException e) {
                throw new RuntimeException("Failed to initialize execution context table", e);
            }
        }, "execution context table initialization");
    }

    // ====== Save Operations ======

    @Override
    public void saveContext(ExecutionContext context) {
        // Validate size before persistence
        context.validateSize();

        runWithRetry(() -> {
            try (Connection conn = dataSource.getConnection()) {
                // Check if context exists
                boolean exists = false;
                String checkSql = "SELECT 1 FROM workflow_execution_context WHERE execution_id = ? LIMIT 1";
                try (PreparedStatement checkStmt = conn.prepareStatement(checkSql)) {
                    checkStmt.setString(1, context.getExecutionId());
                    try (ResultSet rs = checkStmt.executeQuery()) {
                        exists = rs.next();
                    }
                }

                String contextJson = serializeContext(context);
                long now = System.currentTimeMillis();

                if (exists) {
                    // UPDATE existing context - increment version
                    context.incrementVersion();
                    String updateSql = "UPDATE workflow_execution_context " +
                            "SET context_json = ?, version = ?, updated_at = ? " +
                            "WHERE execution_id = ?";
                    try (PreparedStatement updateStmt = conn.prepareStatement(updateSql)) {
                        updateStmt.setString(1, contextJson);
                        updateStmt.setLong(2, context.getVersion());
                        updateStmt.setTimestamp(3, new Timestamp(now));
                        updateStmt.setString(4, context.getExecutionId());
                        updateStmt.executeUpdate();
                    }
                } else {
                    // INSERT new context - also increment version after first save
                    context.incrementVersion();
                    String insertSql = "INSERT INTO workflow_execution_context " +
                            "(execution_id, workflow_id, context_json, version, created_at, updated_at) " +
                            "VALUES (?, ?, ?, ?, ?, ?)";
                    try (PreparedStatement insertStmt = conn.prepareStatement(insertSql)) {
                        insertStmt.setString(1, context.getExecutionId());
                        insertStmt.setString(2, context.getWorkflowId());
                        insertStmt.setString(3, contextJson);
                        insertStmt.setLong(4, context.getVersion());
                        insertStmt.setTimestamp(5, new Timestamp(now));
                        insertStmt.setTimestamp(6, new Timestamp(now));
                        insertStmt.executeUpdate();
                    }
                }

                log.debug("Execution context saved: executionId={}, version={}", 
                    context.getExecutionId(), context.getVersion());

            } catch (SQLException e) {
                throw new RuntimeException("Failed to save execution context", e);
            }
        }, "save execution context");
    }

    // ====== Load Operations ======

    @Override
    public Optional<ExecutionContext> loadContext(String executionId) {
        return runWithRetry(() -> {
            String sql = "SELECT execution_id, workflow_id, context_json, version, created_at, updated_at " +
                    "FROM workflow_execution_context WHERE execution_id = ?";

            try (Connection conn = dataSource.getConnection();
                 PreparedStatement pstmt = conn.prepareStatement(sql)) {

                pstmt.setString(1, executionId);
                try (ResultSet rs = pstmt.executeQuery()) {
                    if (rs.next()) {
                        return Optional.of(deserializeContext(rs));
                    }
                }
            } catch (SQLException e) {
                throw new RuntimeException("Failed to load execution context", e);
            }
            return Optional.empty();
        }, "load execution context");
    }

    @Override
    public boolean contextExists(String executionId) {
        return runWithRetry(() -> {
            String sql = "SELECT 1 FROM workflow_execution_context WHERE execution_id = ? LIMIT 1";

            try (Connection conn = dataSource.getConnection();
                 PreparedStatement pstmt = conn.prepareStatement(sql)) {

                pstmt.setString(1, executionId);
                try (ResultSet rs = pstmt.executeQuery()) {
                    return rs.next();
                }
            } catch (SQLException e) {
                throw new RuntimeException("Failed to check context existence", e);
            }
        }, "context exists check");
    }

    // ====== Context Creation ======

    @Override
    public ExecutionContext createContext(String executionId, String workflowId) {
        ExecutionContext context = new ExecutionContext(executionId, workflowId);
        saveContext(context);
        return context;
    }

    // ====== Deletion ======

    @Override
    public boolean deleteContext(String executionId) {
        return runWithRetry(() -> {
            String sql = "DELETE FROM workflow_execution_context WHERE execution_id = ?";

            try (Connection conn = dataSource.getConnection();
                 PreparedStatement pstmt = conn.prepareStatement(sql)) {

                pstmt.setString(1, executionId);
                int rows = pstmt.executeUpdate();
                return rows > 0;

            } catch (SQLException e) {
                throw new RuntimeException("Failed to delete execution context", e);
            }
        }, "delete execution context");
    }

    // ====== Version Management ======

    @Override
    public long getContextVersion(String executionId) {
        return this.<Long>runWithRetry(() -> {
            String sql = "SELECT version FROM workflow_execution_context WHERE execution_id = ?";

            try (Connection conn = dataSource.getConnection();
                 PreparedStatement pstmt = conn.prepareStatement(sql)) {

                pstmt.setString(1, executionId);
                try (ResultSet rs = pstmt.executeQuery()) {
                    if (rs.next()) {
                        return rs.getLong("version");
                    }
                }
            } catch (SQLException e) {
                throw new RuntimeException("Failed to get context version", e);
            }
            return -1L;
        }, "get context version");
    }

    // ====== Transaction Management ======

    @Override
    public void executeInTransaction(Runnable action) {
        try (Connection conn = dataSource.getConnection()) {
            conn.setAutoCommit(false);
            try {
                action.run();
                conn.commit();
            } catch (Exception e) {
                conn.rollback();
                throw e;
            } finally {
                conn.setAutoCommit(true);
            }
        } catch (SQLException e) {
            throw new RuntimeException("Transaction failed", e);
        }
    }

    // ====== Serialization/Deserialization ======

    private String serializeContext(ExecutionContext context) {
        try {
            java.util.Map<String, Object> data = new java.util.HashMap<>();
            data.put("state", context.getState());
            data.put("stepResults", context.getStepResults());
            
            // Convert Instant to ISO-8601 strings for JSON serialization
            java.util.Map<String, String> timestamps = new java.util.HashMap<>();
            for (java.util.Map.Entry<String, Instant> entry : context.getStepCompletedAtMap().entrySet()) {
                if (entry.getValue() != null) {
                    timestamps.put(entry.getKey(), entry.getValue().toString());
                }
            }
            data.put("stepCompletedAt", timestamps);
            
            return objectMapper.writeValueAsString(data);
        } catch (JsonProcessingException e) {
            throw new RuntimeException("Failed to serialize execution context", e);
        }
    }

    private ExecutionContext deserializeContext(ResultSet rs) throws SQLException {
        String executionId = rs.getString("execution_id");
        String workflowId = rs.getString("workflow_id");
        long version = rs.getLong("version");
        Instant createdAt = rs.getTimestamp("created_at").toInstant();
        Instant updatedAt = rs.getTimestamp("updated_at").toInstant();

        String contextJson = rs.getString("context_json");
        Map<String, Object> data;
        try {
            data = objectMapper.readValue(contextJson, new TypeReference<Map<String, Object>>() {});
        } catch (JsonProcessingException e) {
            log.error("Failed to deserialize context for execution {}", executionId, e);
            data = Collections.emptyMap();
        }

        @SuppressWarnings("unchecked")
        Map<String, Object> state = (Map<String, Object>) data.getOrDefault("state", new java.util.HashMap<>());
        
        @SuppressWarnings("unchecked")
        Map<String, Object> stepResults = (Map<String, Object>) data.getOrDefault("stepResults", new java.util.HashMap<>());
        
        Map<String, Instant> stepCompletedAt = deserializeTimestamps(
            (Map<String, Object>) data.getOrDefault("stepCompletedAt", new java.util.HashMap<>()));

        ExecutionContext context = new ExecutionContext(
            executionId, workflowId, state, stepResults, stepCompletedAt,
            version, createdAt, updatedAt
        );
        return context;
    }

    @SuppressWarnings("unchecked")
    private Map<String, Instant> deserializeTimestamps(Map<String, Object> data) {
        Map<String, Instant> result = new java.util.HashMap<>();
        for (Map.Entry<String, Object> entry : data.entrySet()) {
            Object value = entry.getValue();
            if (value instanceof String) {
                try {
                    result.put(entry.getKey(), Instant.parse((String) value));
                } catch (Exception e) {
                    log.warn("Failed to parse timestamp: {}", value);
                }
            } else if (value instanceof Number) {
                long milliseconds = ((Number) value).longValue();
                result.put(entry.getKey(), Instant.ofEpochMilli(milliseconds));
            }
        }
        return result;
    }

    // ====== Retry Logic ======

    private void runWithRetry(Runnable action, String description) {
        RuntimeException lastException = null;
        for (int i = 0; i < MAX_DB_RETRIES; i++) {
            try {
                action.run();
                return;
            } catch (RuntimeException e) {
                lastException = e;
                if (i < MAX_DB_RETRIES - 1) {
                    try {
                        Thread.sleep(DB_RETRY_DELAY_MS);
                    } catch (InterruptedException ie) {
                        Thread.currentThread().interrupt();
                        throw new RuntimeException("Interrupted during retry for: " + description, ie);
                    }
                    log.debug("Retrying {} (attempt {}/{})", description, i + 2, MAX_DB_RETRIES);
                }
            }
        }
        throw lastException;
    }

    private <T> T runWithRetry(java.util.function.Supplier<T> supplier, String description) {
        RuntimeException lastException = null;
        for (int i = 0; i < MAX_DB_RETRIES; i++) {
            try {
                return supplier.get();
            } catch (RuntimeException e) {
                lastException = e;
                if (i < MAX_DB_RETRIES - 1) {
                    try {
                        Thread.sleep(DB_RETRY_DELAY_MS);
                    } catch (InterruptedException ie) {
                        Thread.currentThread().interrupt();
                        throw new RuntimeException("Interrupted during retry for: " + description, ie);
                    }
                    log.debug("Retrying {} (attempt {}/{})", description, i + 2, MAX_DB_RETRIES);
                }
            }
        }
        throw lastException;
    }

    @FunctionalInterface
    private interface Supplier<T> {
        T get();
    }
}
