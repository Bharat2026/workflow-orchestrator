package com.bharatkrishna.workfloworchestrator.infrastructure.persistence;

import com.bharatkrishna.workfloworchestrator.core.model.WorkflowDefinition;
import com.bharatkrishna.workfloworchestrator.runtime.model.WorkflowDefinitionEntity;
import com.bharatkrishna.workfloworchestrator.core.repository.WorkflowDefinitionRepository;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;

import javax.sql.DataSource;
import java.sql.*;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;

public class JdbcWorkflowDefinitionRepository implements WorkflowDefinitionRepository {

    private final DataSource dataSource;
    private final ObjectMapper objectMapper = new ObjectMapper();

    public JdbcWorkflowDefinitionRepository(String connectionUrl, String username, String password) {
        HikariConfig config = new HikariConfig();
        config.setJdbcUrl(connectionUrl);
        config.setUsername(username);
        config.setPassword(password);
        config.setMaximumPoolSize(5); // Smaller pool for registry
        config.setPoolName("WorkflowRegistryPool");

        this.dataSource = new HikariDataSource(config);
        initializeDatabase();
    }

    private void initializeDatabase() {
        try (Connection conn = dataSource.getConnection();
             Statement stmt = conn.createStatement()) {
            
            stmt.execute("CREATE TABLE IF NOT EXISTS workflow_definitions (" +
                    "id VARCHAR(255) PRIMARY KEY, " +
                    "name VARCHAR(255) NOT NULL, " +
                    "version INT NOT NULL, " +
                    "status VARCHAR(50) NOT NULL, " +
                    "definition_json TEXT NOT NULL, " +
                    "created_at TIMESTAMP NOT NULL, " +
                    "UNIQUE(name, version))");
                    
        } catch (SQLException e) {
            throw new RuntimeException("Failed to initialize workflow definitions table", e);
        }
    }

    @Override
    public void save(WorkflowDefinition definition) {
        // Map domain object to persistence entity
        WorkflowDefinitionEntity entity = new WorkflowDefinitionEntity(
                UUID.randomUUID().toString(),
                definition.getName(),
                definition.getVersion(),
                "ACTIVE", // Default status
                definition,
                Instant.now()
        );

        String sql = "INSERT INTO workflow_definitions (id, name, version, status, definition_json, created_at) VALUES (?, ?, ?, ?, ?, ?)";
        try (Connection conn = dataSource.getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            
            pstmt.setString(1, entity.id());
            pstmt.setString(2, entity.name());
            pstmt.setInt(3, entity.version());
            pstmt.setString(4, entity.status());
            try {
                pstmt.setString(5, objectMapper.writeValueAsString(entity.definition()));
            } catch (JsonProcessingException e) {
                throw new RuntimeException("Failed to serialize workflow definition", e);
            }
            pstmt.setTimestamp(6, Timestamp.from(entity.createdAt()));
            
            pstmt.executeUpdate();
        } catch (SQLException e) {
            throw new RuntimeException("Failed to save workflow definition", e);
        }
    }

    public Optional<WorkflowDefinitionEntity> findEntityById(String id) {
        String sql = "SELECT * FROM workflow_definitions WHERE id = ?";
        return findOneEntity(sql, id);
    }

    @Override
    public Optional<WorkflowDefinition> findByNameAndVersion(String name, int version) {
        String sql = "SELECT * FROM workflow_definitions WHERE name = ? AND version = ?";
        return findOneEntity(sql, name, version).map(WorkflowDefinitionEntity::definition);
    }

    @Override
    public Optional<WorkflowDefinition> findLatestActive(String name) {
        // Find the active version with the highest version number
        String sql = "SELECT * FROM workflow_definitions WHERE name = ? AND status = 'ACTIVE' ORDER BY version DESC LIMIT 1";
        return findOneEntity(sql, name).map(WorkflowDefinitionEntity::definition);
    }

    @Override
    public List<WorkflowDefinition> findAllVersions(String name) {
        String sql = "SELECT * FROM workflow_definitions WHERE name = ? ORDER BY version DESC";
        List<WorkflowDefinitionEntity> entities = new ArrayList<>();
        try (Connection conn = dataSource.getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            
            pstmt.setString(1, name);
            try (ResultSet rs = pstmt.executeQuery()) {
                while (rs.next()) {
                    entities.add(mapRowToEntity(rs));
                }
            }
        } catch (SQLException e) {
            throw new RuntimeException("Failed to find workflow versions", e);
        }
        return entities.stream().map(WorkflowDefinitionEntity::definition).collect(Collectors.toList());
    }

    @Override
    public void updateStatus(String name, int version, String status) {
        String sql = "UPDATE workflow_definitions SET status = ? WHERE name = ? AND version = ?";
        try (Connection conn = dataSource.getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            
            pstmt.setString(1, status);
            pstmt.setString(2, name);
            pstmt.setInt(3, version);
            
            int rows = pstmt.executeUpdate();
            if (rows == 0) {
                // Should we throw exception or just log? 
                // Throwing exception is better for API feedback
                throw new RuntimeException("Workflow definition not found for status update: " + name + " v" + version);
            }
        } catch (SQLException e) {
            throw new RuntimeException("Failed to update workflow definition status", e);
        }
    }

    // Private helper to find one entity
    private Optional<WorkflowDefinitionEntity> findOneEntity(String sql, Object... params) {
        try (Connection conn = dataSource.getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            
            for (int i = 0; i < params.length; i++) {
                pstmt.setObject(i + 1, params[i]);
            }
            
            try (ResultSet rs = pstmt.executeQuery()) {
                if (rs.next()) {
                    return Optional.of(mapRowToEntity(rs));
                }
            }
        } catch (SQLException e) {
            throw new RuntimeException("Failed to query workflow definition", e);
        }
        return Optional.empty();
    }

    private WorkflowDefinitionEntity mapRowToEntity(ResultSet rs) throws SQLException {
        try {
            WorkflowDefinition def = objectMapper.readValue(rs.getString("definition_json"), WorkflowDefinition.class);
            return new WorkflowDefinitionEntity(
                    rs.getString("id"),
                    rs.getString("name"),
                    rs.getInt("version"),
                    rs.getString("status"),
                    def,
                    rs.getTimestamp("created_at").toInstant()
            );
        } catch (JsonProcessingException e) {
            throw new RuntimeException("Failed to deserialize workflow definition", e);
        }
    }
}
