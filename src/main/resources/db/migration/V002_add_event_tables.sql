-- V3.5: Event-Driven Triggers
-- Creates tables for event routing, audit trail, and waiting step tracking

-- Event trigger configuration
-- Maps event types to workflow definitions
-- Optional filters allow fine-grained control
CREATE TABLE IF NOT EXISTS event_triggers (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    event_type VARCHAR(255) NOT NULL UNIQUE,
    workflow_definition_id BIGINT NOT NULL,
    filters JSON,
    is_active BOOLEAN DEFAULT TRUE,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    created_by VARCHAR(255),
    FOREIGN KEY (workflow_definition_id) REFERENCES workflow_definitions(id),
    INDEX idx_event_type (event_type),
    INDEX idx_active (is_active)
);

-- Event history (immutable audit trail)
-- Complete record of every event that triggered or resumed workflows
CREATE TABLE IF NOT EXISTS event_history (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    event_id VARCHAR(255) NOT NULL UNIQUE,
    event_type VARCHAR(255) NOT NULL,
    payload JSON,
    correlation_id VARCHAR(255),
    execution_id BIGINT,
    status VARCHAR(50),
    source VARCHAR(255),
    timestamp TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    processed_at TIMESTAMP NULL,
    error_message TEXT,
    FOREIGN KEY (execution_id) REFERENCES workflow_executions(id),
    INDEX idx_event_type (event_type),
    INDEX idx_execution_id (execution_id),
    INDEX idx_correlation_id (correlation_id),
    INDEX idx_status (status),
    INDEX idx_timestamp (timestamp)
);

-- Track which steps are waiting for events
-- Used to find workflows to resume when events arrive
-- Also used for timeout handling
CREATE TABLE IF NOT EXISTS waiting_steps (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    execution_id BIGINT NOT NULL,
    step_id VARCHAR(255) NOT NULL,
    event_type VARCHAR(255) NOT NULL,
    timeout_at TIMESTAMP NOT NULL,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    UNIQUE KEY unique_waiting_step (execution_id, step_id),
    FOREIGN KEY (execution_id) REFERENCES workflow_executions(id),
    INDEX idx_event_type (event_type),
    INDEX idx_timeout_at (timeout_at),
    INDEX idx_event_type_timeout (event_type, timeout_at)
);
