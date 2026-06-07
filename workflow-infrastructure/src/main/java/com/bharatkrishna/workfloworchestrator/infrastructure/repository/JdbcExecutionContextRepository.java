package com.bharatkrishna.workfloworchestrator.infrastructure.repository;

import com.bharatkrishna.workfloworchestrator.core.context.ExecutionContextRepository;
import com.bharatkrishna.workfloworchestrator.core.context.OptimisticLockException;
import com.bharatkrishna.workfloworchestrator.core.context.WorkflowContext;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.sql.DataSource;
import java.sql.*;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;

/**
 * JDBC-based implementation of ExecutionContextRepository
 * 
 * Uses optimistic locking with version numbers:
 * - Read context with current version
 * - Modify context
 * - Save: UPDATE ... SET version = version + 1 WHERE version = ?
 * - If no rows updated: OptimisticLockException (concurrent modification)
 */
public class JdbcExecutionContextRepository implements ExecutionContextRepository {
    private static final Logger logger = LoggerFactory.getLogger(JdbcExecutionContextRepository.class);

    private final DataSource dataSource;
    private final ObjectMapper objectMapper;

    private static final String TABLE_NAME = "workflow_context";

    // SQL Queries
    private static final String SELECT_CONTEXT = 
        "SELECT execution_id, context_json, context_version, created_at, updated_at " +
        "FROM " + TABLE_NAME + " WHERE execution_id = ?";

    private static final String INSERT_CONTEXT =
        "INSERT INTO " + TABLE_NAME + 
        " (execution_id, context_json, context_version, created_at, updated_at) " +
        "VALUES (?, ?, ?, ?, ?)";

    private static final String UPDATE_CONTEXT =
        "UPDATE " + TABLE_NAME + 
        " SET context_json = ?, context_version = context_version + 1, updated_at = ? " +
        "WHERE execution_id = ? AND context_version = ?";

    private static final String DELETE_CONTEXT =
        "DELETE FROM " + TABLE_NAME + " WHERE execution_id = ?";

    private static final String EXISTS_CONTEXT =
        "SELECT 1 FROM " + TABLE_NAME + " WHERE execution_id = ? LIMIT 1";

    public JdbcExecutionContextRepository(DataSource dataSource) {
        this.dataSource = dataSource;
        this.objectMapper = new ObjectMapper();
    }

    @Override
    public WorkflowContext getContext(String executionId) {
        logger.debug("Loading context for execution: {}", executionId);

        try (Connection conn = dataSource.getConnection();
             PreparedStatement stmt = conn.prepareStatement(SELECT_CONTEXT)) {

            stmt.setString(1, executionId);
            ResultSet rs = stmt.executeQuery();

            if (rs.next()) {
                return mapRowToContext(rs);
            }

            logger.debug("Context not found for execution: {}", executionId);
            return null;

        } catch (SQLException e) {
            logger.error("Error loading context for execution {}", executionId, e);
            throw new RuntimeException("Failed to load context: " + e.getMessage(), e);
        }
    }

    @Override
    public void saveContext(WorkflowContext context) {
        if (!contextExists(context.getExecutionId())) {
            insertContext(context);
        } else {
            updateContext(context);
        }
    }

    private void insertContext(WorkflowContext context) {
        logger.debug("Inserting context for execution: {}", context.getExecutionId());

        try (Connection conn = dataSource.getConnection();
             PreparedStatement stmt = conn.prepareStatement(INSERT_CONTEXT)) {

            String contextJson = serializeContext(context);
            Instant now = Instant.now();

            stmt.setString(1, context.getExecutionId());
            stmt.setString(2, contextJson);
            stmt.setLong(3, context.getVersion());
            stmt.setTimestamp(4, Timestamp.from(now));
            stmt.setTimestamp(5, Timestamp.from(now));

            int rowsInserted = stmt.executeUpdate();
            if (rowsInserted != 1) {
                throw new RuntimeException("Failed to insert context: unexpected row count");
            }

            logger.debug("Context inserted successfully for execution: {}", context.getExecutionId());

        } catch (SQLException e) {
            logger.error("Error inserting context for execution {}", context.getExecutionId(), e);
            throw new RuntimeException("Failed to insert context: " + e.getMessage(), e);
        }
    }

    private void updateContext(WorkflowContext context) {
        logger.debug("Updating context for execution: {} (version: {})", 
            context.getExecutionId(), context.getVersion());

        try (Connection conn = dataSource.getConnection();
             PreparedStatement stmt = conn.prepareStatement(UPDATE_CONTEXT)) {

            String contextJson = serializeContext(context);
            Instant now = Instant.now();

            stmt.setString(1, contextJson);
            stmt.setTimestamp(2, Timestamp.from(now));
            stmt.setString(3, context.getExecutionId());
            stmt.setLong(4, context.getVersion());

            int rowsUpdated = stmt.executeUpdate();

            if (rowsUpdated == 0) {
                // Version mismatch - optimistic lock failure
                logger.warn("Optimistic lock failed for execution: {}", context.getExecutionId());
                
                // Get actual version for error message
                long actualVersion = getContextVersion(context.getExecutionId());
                throw new OptimisticLockException(
                    context.getExecutionId(),
                    context.getVersion(),
                    actualVersion
                );
            }

            if (rowsUpdated != 1) {
                throw new RuntimeException("Unexpected row count on update: " + rowsUpdated);
            }

            logger.debug("Context updated successfully for execution: {} (new version: {})", 
                context.getExecutionId(), context.getVersion() + 1);

        } catch (SQLException e) {
            logger.error("Error updating context for execution {}", context.getExecutionId(), e);
            throw new RuntimeException("Failed to update context: " + e.getMessage(), e);
        }
    }

    @Override
    public void deleteContext(String executionId) {
        logger.debug("Deleting context for execution: {}", executionId);

        try (Connection conn = dataSource.getConnection();
             PreparedStatement stmt = conn.prepareStatement(DELETE_CONTEXT)) {

            stmt.setString(1, executionId);
            stmt.executeUpdate();

            logger.debug("Context deleted for execution: {}", executionId);

        } catch (SQLException e) {
            logger.error("Error deleting context for execution {}", executionId, e);
            throw new RuntimeException("Failed to delete context: " + e.getMessage(), e);
        }
    }

    @Override
    public boolean contextExists(String executionId) {
        try (Connection conn = dataSource.getConnection();
             PreparedStatement stmt = conn.prepareStatement(EXISTS_CONTEXT)) {

            stmt.setString(1, executionId);
            ResultSet rs = stmt.executeQuery();

            return rs.next();

        } catch (SQLException e) {
            logger.error("Error checking if context exists for execution {}", executionId, e);
            throw new RuntimeException("Failed to check context existence: " + e.getMessage(), e);
        }
    }

    /**
     * Get current version from database
     */
    private long getContextVersion(String executionId) {
        try (Connection conn = dataSource.getConnection();
             PreparedStatement stmt = conn.prepareStatement(
                 "SELECT context_version FROM " + TABLE_NAME + " WHERE execution_id = ?")) {

            stmt.setString(1, executionId);
            ResultSet rs = stmt.executeQuery();

            if (rs.next()) {
                return rs.getLong("context_version");
            }

            return -1; // Not found

        } catch (SQLException e) {
            logger.error("Error getting context version for execution {}", executionId, e);
            return -1;
        }
    }

    /**
     * Map database row to WorkflowContext object
     */
    private WorkflowContext mapRowToContext(ResultSet rs) throws SQLException {
        String executionId = rs.getString("execution_id");
        String contextJson = rs.getString("context_json");
        long version = rs.getLong("context_version");
        Timestamp createdAt = rs.getTimestamp("created_at");
        Timestamp updatedAt = rs.getTimestamp("updated_at");

        return deserializeContext(executionId, contextJson, version, createdAt, updatedAt);
    }

    /**
     * Serialize context to JSON string
     */
    private String serializeContext(WorkflowContext context) {
        try {
            Map<String, Object> data = new HashMap<>();
            data.put("state", context.getState());
            data.put("stepResults", context.getStepResults());
            
            // Convert timestamps to ISO strings for JSON
            Map<String, String> timestampStrings = new HashMap<>();
            for (Map.Entry<String, Instant> entry : context.getTimestamps().entrySet()) {
                timestampStrings.put(entry.getKey(), entry.getValue().toString());
            }
            data.put("timestamps", timestampStrings);

            return objectMapper.writeValueAsString(data);
        } catch (Exception e) {
            logger.error("Error serializing context", e);
            throw new RuntimeException("Failed to serialize context: " + e.getMessage(), e);
        }
    }

    /**
     * Deserialize context from JSON string
     */
    private WorkflowContext deserializeContext(
            String executionId, 
            String contextJson, 
            long version,
            Timestamp createdAt,
            Timestamp updatedAt) {
        try {
            Map<String, Object> data = objectMapper.readValue(contextJson, Map.class);

            @SuppressWarnings("unchecked")
            Map<String, Object> state = (Map<String, Object>) data.getOrDefault("state", new HashMap<>());

            @SuppressWarnings("unchecked")
            Map<String, Object> stepResults = (Map<String, Object>) data.getOrDefault("stepResults", new HashMap<>());

            // Parse timestamps from ISO strings
            Map<String, Instant> timestamps = new HashMap<>();
            @SuppressWarnings("unchecked")
            Map<String, String> timestampStrings = (Map<String, String>) data.getOrDefault("timestamps", new HashMap<>());
            for (Map.Entry<String, String> entry : timestampStrings.entrySet()) {
                timestamps.put(entry.getKey(), Instant.parse(entry.getValue()));
            }

            return new WorkflowContext.Builder()
                .executionId(executionId)
                .state(state)
                .stepResults(stepResults)
                .timestamps(timestamps)
                .version(version)
                .createdAt(createdAt.toInstant())
                .updatedAt(updatedAt.toInstant())
                .build();

        } catch (Exception e) {
            logger.error("Error deserializing context", e);
            throw new RuntimeException("Failed to deserialize context: " + e.getMessage(), e);
        }
    }
}
