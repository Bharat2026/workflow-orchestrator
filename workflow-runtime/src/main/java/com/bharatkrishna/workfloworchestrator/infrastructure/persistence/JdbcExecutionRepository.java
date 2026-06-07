package com.bharatkrishna.workfloworchestrator.infrastructure.persistence;

import com.bharatkrishna.workfloworchestrator.runtime.model.DeadLetterEntry;
import com.bharatkrishna.workfloworchestrator.runtime.model.ExecutionAuditLog;
import com.bharatkrishna.workfloworchestrator.runtime.model.StepExecution;
import com.bharatkrishna.workfloworchestrator.runtime.model.WorkflowExecution;
import com.bharatkrishna.workfloworchestrator.core.exception.OptimisticLockingFailureException;
import com.bharatkrishna.workfloworchestrator.core.model.enums.ExecutionStatus;
import com.bharatkrishna.workfloworchestrator.core.model.enums.WorkflowStatus;
import com.bharatkrishna.workfloworchestrator.runtime.repository.ExecutionRepository;
import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.sql.DataSource;
import java.sql.*;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * JDBC implementation of the ExecutionRepository using H2.
 * Adheres to Rule 1.1: Infrastructure layer, separated from core domain.
 */
public class JdbcExecutionRepository implements ExecutionRepository {

    private static final Logger log = LoggerFactory.getLogger(JdbcExecutionRepository.class);
    private final DataSource dataSource;
    private final ObjectMapper objectMapper = new ObjectMapper();
    private static final int MAX_DB_RETRIES = 3;
    private static final long DB_RETRY_DELAY_MS = 100;

    public JdbcExecutionRepository(String connectionUrl, String username, String password) {
        HikariConfig config = new HikariConfig();
        config.setJdbcUrl(connectionUrl);
        config.setUsername(username);
        config.setPassword(password);
        config.setMaximumPoolSize(10);
        config.setMinimumIdle(2);
        config.setIdleTimeout(30000);
        config.setConnectionTimeout(5000);
        config.setPoolName("WorkflowEnginePool");
        
        this.dataSource = new HikariDataSource(config);
        initializeDatabase();
    }

    private WorkflowExecution mapToWorkflowExecution(ResultSet rs) throws SQLException {
        List<String> activeStepIds = new ArrayList<>();
        String activeStepIdsJson = null;
        try {
             activeStepIdsJson = rs.getString("active_step_ids");
        } catch (SQLException e) {
             // Ignore if column doesn't exist (backward compatibility)
        }
        
        if (activeStepIdsJson != null && !activeStepIdsJson.isEmpty() && !activeStepIdsJson.equals("[]")) {
            try {
                activeStepIds = objectMapper.readValue(activeStepIdsJson, new TypeReference<List<String>>() {});
            } catch (JsonProcessingException e) {
                log.error("Failed to deserialize active_step_ids for execution: {}", rs.getString("execution_id"), e);
            }
        }

        return new WorkflowExecution(
                rs.getString("execution_id"),
                rs.getString("workflow_id"),
                rs.getInt("version"),
                WorkflowStatus.valueOf(rs.getString("status")),
                rs.getString("current_step_id"),
                activeStepIds,
                rs.getTimestamp("started_at").toInstant(),
                rs.getTimestamp("completed_at") != null ? rs.getTimestamp("completed_at").toInstant() : null,
                rs.getLong("entity_version"),
                rs.getString("idempotency_key"),
                rs.getString("failure_reason"),
                rs.getString("locked_by"),
                rs.getTimestamp("lock_expiration") != null ? rs.getTimestamp("lock_expiration").toInstant() : null
        );
    }

    @Override
    public List<WorkflowExecution> findAllExecutions() {
        return executeTransactionalWithResult(conn -> {
            List<WorkflowExecution> results = new ArrayList<>();
            String sql = "SELECT * FROM workflow_executions ORDER BY started_at DESC";
            try (PreparedStatement pstmt = conn.prepareStatement(sql);
                 ResultSet rs = pstmt.executeQuery()) {
                while (rs.next()) {
                    results.add(mapToWorkflowExecution(rs));
                }
            }
            return results;
        }, "findAllExecutions");
    }

    private void initializeDatabase() {
        runWithRetry(() -> {
            try (Connection conn = dataSource.getConnection();
                 Statement stmt = conn.createStatement()) {

                // Workflow Executions table
                stmt.execute("CREATE TABLE IF NOT EXISTS workflow_executions (" +
                        "execution_id VARCHAR(255) PRIMARY KEY, " +
                        "workflow_id VARCHAR(255) NOT NULL, " +
                        "version INT DEFAULT 1, " +
                        "status VARCHAR(50) NOT NULL, " +
                        "current_step_id VARCHAR(255), " +
                        "started_at TIMESTAMP NOT NULL, " +
                        "completed_at TIMESTAMP, " +
                        "entity_version BIGINT DEFAULT 0, " +
                        "idempotency_key VARCHAR(255) UNIQUE, " +
                        "failure_reason TEXT, " +
                        "locked_by VARCHAR(255), " +
                        "lock_expiration TIMESTAMP, " +
                        "active_step_ids TEXT)");

                // Ensure columns exist (for migrations)
                try {
                    stmt.execute("ALTER TABLE workflow_executions ADD COLUMN IF NOT EXISTS failure_reason TEXT");
                    stmt.execute("ALTER TABLE workflow_executions ADD COLUMN IF NOT EXISTS locked_by VARCHAR(255)");
                    stmt.execute("ALTER TABLE workflow_executions ADD COLUMN IF NOT EXISTS lock_expiration TIMESTAMP");
                    stmt.execute("ALTER TABLE workflow_executions ADD COLUMN IF NOT EXISTS active_step_ids TEXT");
                } catch (SQLException e) {
                    // Ignore if columns already exist or not supported by DB
                }

                // Step Executions table (Existing)
                stmt.execute("CREATE TABLE IF NOT EXISTS step_executions (" +
                        "step_id VARCHAR(255) NOT NULL, " +
                        "execution_id VARCHAR(255) NOT NULL, " +
                        "status VARCHAR(50) NOT NULL, " +
                        "attempt_count INT DEFAULT 0, " +
                        "last_error TEXT, " +
                        "retry_at TIMESTAMP, " +
                        "started_at TIMESTAMP NOT NULL, " +
                        "completed_at TIMESTAMP, " +
                        "input_data TEXT, " +
                        "output_data TEXT, " +
                        "PRIMARY KEY (step_id, execution_id), " +
                        "FOREIGN KEY (execution_id) REFERENCES workflow_executions(execution_id))");

                // Audit Log Table
                stmt.execute("CREATE TABLE IF NOT EXISTS execution_audit_log (" +
                        "id BIGINT GENERATED BY DEFAULT AS IDENTITY PRIMARY KEY, " +
                        "execution_id VARCHAR(255) NOT NULL, " +
                        "step_id VARCHAR(255), " +
                        "event_type VARCHAR(50) NOT NULL, " +
                        "event_data TEXT, " +
                        "timestamp TIMESTAMP DEFAULT CURRENT_TIMESTAMP, " +
                        "FOREIGN KEY (execution_id) REFERENCES workflow_executions(execution_id))");

                // Dead Letter Queue table
                stmt.execute("CREATE TABLE IF NOT EXISTS dead_letter_steps (" +
                        "id VARCHAR(36) PRIMARY KEY, " +
                        "execution_id VARCHAR(255) NOT NULL, " +
                        "step_id VARCHAR(255) NOT NULL, " +
                        "error_message TEXT, " +
                        "stack_trace TEXT, " +
                        "created_at TIMESTAMP NOT NULL)");

            } catch (SQLException e) {
                throw new RuntimeException("Failed to initialize database", e);
            }
        }, "database initialization");
    }

    @Override
    public void saveAuditLog(ExecutionAuditLog auditLog) {
        runWithRetry(() -> {
            String sql = "INSERT INTO execution_audit_log (execution_id, step_id, event_type, event_data, timestamp) VALUES (?, ?, ?, ?, ?)";
            try (Connection conn = dataSource.getConnection();
                 PreparedStatement pstmt = conn.prepareStatement(sql)) {
                
                pstmt.setString(1, auditLog.getExecutionId());
                pstmt.setString(2, auditLog.getStepId());
                pstmt.setString(3, auditLog.getEventType());
                pstmt.setString(4, auditLog.getEventData());
                pstmt.setTimestamp(5, Timestamp.from(auditLog.getTimestamp()));
                
                pstmt.executeUpdate();
            } catch (SQLException e) {
                throw new RuntimeException("Failed to save audit log", e);
            }
        });
    }

    private void runWithRetry(Runnable action) {
        runWithRetry(action, "unknown operation");
    }

    private void runWithRetry(Runnable action, String operationName) {
        int attempts = 0;
        while (attempts < MAX_DB_RETRIES) {
            try (Connection conn = dataSource.getConnection()) {
                conn.setAutoCommit(false);
                try {
                    action.run();
                    conn.commit();
                    return;
                } catch (Exception e) {
                    conn.rollback();
                    throw new RuntimeException("Transaction failed for " + operationName, e);
                }
            } catch (SQLException e) {
                attempts++;
                if (attempts >= MAX_DB_RETRIES) {
                    throw new RuntimeException("Failed after " + MAX_DB_RETRIES + " retries for " + operationName, e);
                }
                try {
                    Thread.sleep(DB_RETRY_DELAY_MS);
                } catch (InterruptedException ie) {
                    Thread.currentThread().interrupt();
                    throw new RuntimeException(e);
                }
            }
        }
    }

    @FunctionalInterface
    private interface SqlAction {
        void execute(Connection conn) throws SQLException;
    }

    @FunctionalInterface
    private interface SqlResultAction<T> {
        T execute(Connection conn) throws SQLException;
    }

    private final ThreadLocal<Connection> currentConnection = new ThreadLocal<>();

    @Override
    public void executeInTransaction(Runnable action) {
        if (currentConnection.get() != null) {
            action.run();
            return;
        }

        int attempts = 0;
        while (attempts < MAX_DB_RETRIES) {
            try (Connection conn = dataSource.getConnection()) {
                conn.setAutoCommit(false);
                currentConnection.set(conn);
                try {
                    action.run();
                    conn.commit();
                    return;
                } catch (Exception e) {
                    try {
                        conn.rollback();
                    } catch (SQLException rollbackEx) {
                        e.addSuppressed(rollbackEx);
                    }
                    throw e;
                } finally {
                    currentConnection.remove();
                }
            } catch (SQLException e) {
                attempts++;
                if (attempts >= MAX_DB_RETRIES) {
                    throw new RuntimeException("Transaction failed after " + MAX_DB_RETRIES + " retries", e);
                }
                try {
                    Thread.sleep(DB_RETRY_DELAY_MS);
                } catch (InterruptedException ie) {
                    Thread.currentThread().interrupt();
                    throw new RuntimeException(ie);
                }
            } catch (Exception e) {
                throw new RuntimeException("Transaction failed", e);
            }
        }
    }

    private <T> T executeTransactionalWithResult(SqlResultAction<T> action, String operationName) {
        if (currentConnection.get() != null) {
            try {
                return action.execute(currentConnection.get());
            } catch (SQLException e) {
                throw new RuntimeException("Nested transaction failed for " + operationName, e);
            }
        }

        int attempts = 0;
        while (attempts < MAX_DB_RETRIES) {
            try (Connection conn = dataSource.getConnection()) {
                conn.setAutoCommit(false);
                currentConnection.set(conn);
                try {
                    T result = action.execute(conn);
                    conn.commit();
                    return result;
                } catch (SQLException e) {
                    conn.rollback();
                    throw e;
                } finally {
                    currentConnection.remove();
                }
            } catch (SQLException e) {
                attempts++;
                if (attempts >= MAX_DB_RETRIES) {
                    throw new RuntimeException("Transaction failed for " + operationName + " after " + MAX_DB_RETRIES + " retries", e);
                }
                try {
                    Thread.sleep(DB_RETRY_DELAY_MS);
                } catch (InterruptedException ie) {
                    Thread.currentThread().interrupt();
                    throw new RuntimeException(ie);
                }
            }
        }
        return null;
    }

    private void executeTransactional(SqlAction action, String operationName) {
        if (currentConnection.get() != null) {
            try {
                action.execute(currentConnection.get());
                return;
            } catch (SQLException e) {
                throw new RuntimeException("Nested transaction failed for " + operationName, e);
            }
        }

        int attempts = 0;
        while (attempts < MAX_DB_RETRIES) {
            try (Connection conn = dataSource.getConnection()) {
                conn.setAutoCommit(false);
                currentConnection.set(conn);
                try {
                    action.execute(conn);
                    conn.commit();
                    return;
                } catch (SQLException e) {
                    conn.rollback();
                    throw e;
                } finally {
                    currentConnection.remove();
                }
            } catch (SQLException e) {
                attempts++;
                if (attempts >= MAX_DB_RETRIES) {
                    throw new RuntimeException("Transaction failed for " + operationName + " after " + MAX_DB_RETRIES + " retries", e);
                }
                try {
                    Thread.sleep(DB_RETRY_DELAY_MS);
                } catch (InterruptedException ie) {
                    Thread.currentThread().interrupt();
                    throw new RuntimeException(ie);
                }
            }
        }
    }

    @Override
    public void saveDeadLetter(StepExecution step, Throwable error) {
        executeTransactional(conn -> {
            String sql = "INSERT INTO dead_letter_steps (id, execution_id, step_id, error_message, stack_trace, created_at) VALUES (?, ?, ?, ?, ?, ?)";
            try (PreparedStatement pstmt = conn.prepareStatement(sql)) {
                pstmt.setString(1, java.util.UUID.randomUUID().toString());
                pstmt.setString(2, step.getExecutionId());
                pstmt.setString(3, step.getStepId());
                pstmt.setString(4, error != null ? error.getMessage() : "Unknown Error");

                java.io.StringWriter sw = new java.io.StringWriter();
                java.io.PrintWriter pw = new java.io.PrintWriter(sw);
                if (error != null) {
                    error.printStackTrace(pw);
                }
                pstmt.setString(5, sw.toString());

                pstmt.setTimestamp(6, Timestamp.from(java.time.Instant.now()));

                pstmt.executeUpdate();
            }
        }, "saveDeadLetter");
    }

    @Override
    public List<DeadLetterEntry> findAllDeadLetters() {
        return executeTransactionalWithResult(conn -> {
            List<DeadLetterEntry> results = new ArrayList<>();
            String sql = "SELECT * FROM dead_letter_steps ORDER BY created_at DESC";
            try (PreparedStatement pstmt = conn.prepareStatement(sql);
                 ResultSet rs = pstmt.executeQuery()) {
                while (rs.next()) {
                    results.add(new DeadLetterEntry(
                            rs.getString("id"),
                            rs.getString("execution_id"),
                            rs.getString("step_id"),
                            rs.getString("error_message"),
                            rs.getString("stack_trace"),
                            rs.getTimestamp("created_at").toInstant()
                    ));
                }
            }
            return results;
        }, "findAllDeadLetters");
    }

    @Override
    public Optional<DeadLetterEntry> findDeadLetter(String id) {
        return executeTransactionalWithResult(conn -> {
            String sql = "SELECT * FROM dead_letter_steps WHERE id = ?";
            try (PreparedStatement pstmt = conn.prepareStatement(sql)) {
                pstmt.setString(1, id);
                try (ResultSet rs = pstmt.executeQuery()) {
                    if (rs.next()) {
                        return Optional.of(new DeadLetterEntry(
                                rs.getString("id"),
                                rs.getString("execution_id"),
                                rs.getString("step_id"),
                                rs.getString("error_message"),
                                rs.getString("stack_trace"),
                                rs.getTimestamp("created_at").toInstant()
                        ));
                    }
                }
            }
            return Optional.empty();
        }, "findDeadLetter");
    }

    @Override
    public void deleteDeadLetter(String id) {
        executeTransactional(conn -> {
            String sql = "DELETE FROM dead_letter_steps WHERE id = ?";
            try (PreparedStatement pstmt = conn.prepareStatement(sql)) {
                pstmt.setString(1, id);
                pstmt.executeUpdate();
            }
        }, "deleteDeadLetter");
    }

    @Override
    public void saveWorkflowExecution(WorkflowExecution execution) {
        executeTransactional(conn -> {
            long currentVersion = execution.getEntityVersion();
            
            // Serialize activeStepIds
            String activeStepIdsJson = "[]";
            try {
                activeStepIdsJson = objectMapper.writeValueAsString(execution.getActiveStepIds());
            } catch (JsonProcessingException e) {
                log.error("Failed to serialize activeStepIds for execution: {}", execution.getExecutionId(), e);
            }

            // Try Update with optimistic locking check
            String updateSql = "UPDATE workflow_executions SET status = ?, current_step_id = ?, completed_at = ?, entity_version = ?, failure_reason = ?, locked_by = ?, lock_expiration = ?, active_step_ids = ? " +
                               "WHERE execution_id = ? AND entity_version = ?";
            
            boolean updated = false;
            try (PreparedStatement pstmt = conn.prepareStatement(updateSql)) {
                pstmt.setString(1, execution.getStatus().name());
                pstmt.setString(2, execution.getCurrentStepId());
                pstmt.setTimestamp(3, execution.getCompletedAt() != null ? Timestamp.from(execution.getCompletedAt()) : null);
                pstmt.setLong(4, currentVersion + 1);
                pstmt.setString(5, execution.getFailureReason());
                pstmt.setString(6, execution.getLockedBy());
                pstmt.setTimestamp(7, execution.getLockExpiration() != null ? Timestamp.from(execution.getLockExpiration()) : null);
                pstmt.setString(8, activeStepIdsJson);
                pstmt.setString(9, execution.getExecutionId());
                pstmt.setLong(10, currentVersion);
                
                int rows = pstmt.executeUpdate();
                if (rows > 0) {
                    execution.setEntityVersion(currentVersion + 1);
                    updated = true;
                }
            }
            
            if (updated) return;
            
            // If update failed (0 rows), it's either new or a conflict
            // Check if exists
            String checkSql = "SELECT entity_version FROM workflow_executions WHERE execution_id = ?";
            try (PreparedStatement pstmt = conn.prepareStatement(checkSql)) {
                pstmt.setString(1, execution.getExecutionId());
                try (ResultSet rs = pstmt.executeQuery()) {
                    if (rs.next()) {
                        // Exists but version didn't match -> Optimistic Lock Failure
                        long dbVersion = rs.getLong("entity_version");
                        throw new OptimisticLockingFailureException(
                            String.format("Optimistic locking failure for execution %s. DB version: %d, App version: %d", 
                                execution.getExecutionId(), dbVersion, currentVersion));
                    }
                }
            }
            
            // Doesn't exist -> Insert
            String insertSql = "INSERT INTO workflow_executions (execution_id, workflow_id, version, status, current_step_id, started_at, completed_at, entity_version, idempotency_key, failure_reason, locked_by, lock_expiration, active_step_ids) " +
                               "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)";
            try (PreparedStatement pstmt = conn.prepareStatement(insertSql)) {
                pstmt.setString(1, execution.getExecutionId());
                pstmt.setString(2, execution.getWorkflowId());
                pstmt.setInt(3, execution.getVersion());
                pstmt.setString(4, execution.getStatus().name());
                pstmt.setString(5, execution.getCurrentStepId());
                pstmt.setTimestamp(6, Timestamp.from(execution.getStartedAt()));
                pstmt.setTimestamp(7, execution.getCompletedAt() != null ? Timestamp.from(execution.getCompletedAt()) : null);
                pstmt.setLong(8, 0); // Start version at 0
                pstmt.setString(9, execution.getIdempotencyKey());
                pstmt.setString(10, execution.getFailureReason());
                pstmt.setString(11, execution.getLockedBy());
                pstmt.setTimestamp(12, execution.getLockExpiration() != null ? Timestamp.from(execution.getLockExpiration()) : null);
                pstmt.setString(13, activeStepIdsJson);
                pstmt.executeUpdate();
                execution.setEntityVersion(0);
            }
        }, "saveWorkflowExecution");
    }

    @Override
    public Optional<WorkflowExecution> findWorkflowExecution(String executionId) {
        return executeTransactionalWithResult(conn -> {
            String sql = "SELECT * FROM workflow_executions WHERE execution_id = ?";
            try (PreparedStatement pstmt = conn.prepareStatement(sql)) {
                pstmt.setString(1, executionId);
                try (ResultSet rs = pstmt.executeQuery()) {
                    if (rs.next()) {
                        WorkflowExecution execution = mapToWorkflowExecution(rs);
                        
                        // Load steps
                        List<StepExecution> steps = findStepExecutions(executionId);
                        for (StepExecution step : steps) {
                            execution.addStepExecution(step);
                        }
                        
                        return Optional.of(execution);
                    }
                }
            }
            return Optional.empty();
        }, "findWorkflowExecution");
    }

    @Override
    public Optional<WorkflowExecution> findByIdempotencyKey(String idempotencyKey) {
        return executeTransactionalWithResult(conn -> {
            String sql = "SELECT * FROM workflow_executions WHERE idempotency_key = ?";
            try (PreparedStatement pstmt = conn.prepareStatement(sql)) {
                pstmt.setString(1, idempotencyKey);
                try (ResultSet rs = pstmt.executeQuery()) {
                    if (rs.next()) {
                        WorkflowExecution execution = mapToWorkflowExecution(rs);
                        
                        // Load steps
                        List<StepExecution> steps = findStepExecutions(execution.getExecutionId());
                        for (StepExecution step : steps) {
                            execution.addStepExecution(step);
                        }
                        
                        return Optional.of(execution);
                    }
                }
            }
            return Optional.empty();
        }, "findByIdempotencyKey");
    }

    @Override
    public void saveStepExecution(StepExecution stepExecution) {
        executeTransactional(conn -> {
            String outputJson = "{}";
            try {
                outputJson = objectMapper.writeValueAsString(stepExecution.getOutput());
            } catch (JsonProcessingException e) {
                log.error("Failed to serialize step output for step: {}", stepExecution.getStepId(), e);
            }

            String sql = "MERGE INTO step_executions (step_id, execution_id, status, attempt_count, last_error, retry_at, started_at, completed_at, output_data) " +
                         "KEY (step_id, execution_id) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)";
            try (PreparedStatement pstmt = conn.prepareStatement(sql)) {
                pstmt.setString(1, stepExecution.getStepId());
                pstmt.setString(2, stepExecution.getExecutionId());
                pstmt.setString(3, stepExecution.getStatus().name());
                pstmt.setInt(4, stepExecution.getAttemptCount());
                pstmt.setString(5, stepExecution.getLastError());
                pstmt.setTimestamp(6, stepExecution.getRetryAt() != null ? Timestamp.from(stepExecution.getRetryAt()) : null);
                pstmt.setTimestamp(7, Timestamp.from(stepExecution.getStartedAt()));
                pstmt.setTimestamp(8, stepExecution.getCompletedAt() != null ? Timestamp.from(stepExecution.getCompletedAt()) : null);
                pstmt.setString(9, outputJson);
                pstmt.executeUpdate();
            }
        }, "saveStepExecution");
    }

    @Override
    public List<StepExecution> findStepExecutions(String executionId) {
        return executeTransactionalWithResult(conn -> {
            List<StepExecution> results = new ArrayList<>();
            String sql = "SELECT * FROM step_executions WHERE execution_id = ?";
            try (PreparedStatement pstmt = conn.prepareStatement(sql)) {
                pstmt.setString(1, executionId);
                try (ResultSet rs = pstmt.executeQuery()) {
                    while (rs.next()) {
                        Map<String, Object> output = Collections.emptyMap();
                        String outputJson = rs.getString("output_data");
                        if (outputJson != null && !outputJson.isEmpty()) {
                            try {
                                output = objectMapper.readValue(outputJson, new TypeReference<Map<String, Object>>() {});
                            } catch (JsonProcessingException e) {
                                log.error("Failed to deserialize step output for step: {}", rs.getString("step_id"), e);
                            }
                        }

                        StepExecution se = new StepExecution(
                                rs.getString("step_id"),
                                rs.getString("execution_id"),
                                ExecutionStatus.valueOf(rs.getString("status")),
                                rs.getInt("attempt_count"),
                                rs.getString("last_error"),
                                rs.getTimestamp("started_at").toInstant(),
                                rs.getTimestamp("completed_at") != null ? rs.getTimestamp("completed_at").toInstant() : null,
                                output
                        );
                        if (rs.getTimestamp("retry_at") != null) {
                            se.setRetryAt(rs.getTimestamp("retry_at").toInstant());
                        }
                        results.add(se);
                    }
                }
            }
            return results;
        }, "findStepExecutions");
    }

    @Override
    public List<WorkflowExecution> findRunningExecutions() {
        return executeTransactionalWithResult(conn -> {
            List<WorkflowExecution> results = new ArrayList<>();
            // Include CREATED so that new workflows are picked up by the runner/recovery
            String sql = "SELECT * FROM workflow_executions WHERE status IN ('RUNNING', 'CREATED')";
            try (Statement stmt = conn.createStatement();
                 ResultSet rs = stmt.executeQuery(sql)) {
                while (rs.next()) {
                    results.add(mapToWorkflowExecution(rs));
                }
            }
            return results;
        }, "findRunningExecutions");
    }

    @Override
    public Optional<WorkflowExecution> pollAndLockNextExecution(String workerId, java.time.Duration lockDuration) {
        return executeTransactionalWithResult(conn -> {
            for (int i = 0; i < 3; i++) {
                // 1. Find a candidate
                String selectSql = "SELECT execution_id, entity_version FROM workflow_executions " +
                                   "WHERE status IN ('CREATED', 'RUNNING', 'IN_PROGRESS') " +
                                   "AND (locked_by IS NULL OR lock_expiration < ?) " +
                                   "ORDER BY started_at ASC LIMIT 1";
                
                String candidateId = null;
                long candidateVersion = 0;
                
                try (PreparedStatement pstmt = conn.prepareStatement(selectSql)) {
                    pstmt.setTimestamp(1, Timestamp.from(java.time.Instant.now()));
                    try (ResultSet rs = pstmt.executeQuery()) {
                        if (rs.next()) {
                            candidateId = rs.getString("execution_id");
                            candidateVersion = rs.getLong("entity_version");
                        } else {
                            return Optional.empty();
                        }
                    }
                }
                
                // 2. Try to lock it
                String updateSql = "UPDATE workflow_executions " +
                                   "SET locked_by = ?, lock_expiration = ?, status = 'IN_PROGRESS', entity_version = ? " +
                                   "WHERE execution_id = ? AND entity_version = ?";
                
                try (PreparedStatement pstmt = conn.prepareStatement(updateSql)) {
                    java.time.Instant now = java.time.Instant.now();
                    java.time.Instant expiration = now.plus(lockDuration);
                    
                    pstmt.setString(1, workerId);
                    pstmt.setTimestamp(2, Timestamp.from(expiration));
                    pstmt.setLong(3, candidateVersion + 1);
                    pstmt.setString(4, candidateId);
                    pstmt.setLong(5, candidateVersion);
                    
                    int rows = pstmt.executeUpdate();
                    if (rows > 0) {
                        return findWorkflowExecution(candidateId);
                    }
                }
                // Retry if update failed (optimistic lock failure)
            }
            return Optional.empty();
        }, "pollAndLockNextExecution");
    }

    @Override
    public boolean extendLock(String executionId, String workerId, java.time.Duration duration) {
        return Boolean.TRUE.equals(executeTransactionalWithResult(conn -> {
            String sql = "UPDATE workflow_executions " +
                         "SET lock_expiration = ? " +
                         "WHERE execution_id = ? AND locked_by = ? AND status = 'IN_PROGRESS'";
            try (PreparedStatement pstmt = conn.prepareStatement(sql)) {
                java.time.Instant now = java.time.Instant.now();
                pstmt.setTimestamp(1, Timestamp.from(now.plus(duration)));
                pstmt.setString(2, executionId);
                pstmt.setString(3, workerId);
                
                int rows = pstmt.executeUpdate();
                return rows > 0;
            }
        }, "extendLock"));
    }
}
