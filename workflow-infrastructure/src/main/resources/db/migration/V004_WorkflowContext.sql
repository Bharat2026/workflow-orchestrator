-- V3.4: Execution Context Storage
-- Stores shared workflow-level state and step results

-- H2 / MySQL compatible
CREATE TABLE IF NOT EXISTS workflow_context (
    execution_id VARCHAR(255) PRIMARY KEY,
    context_json LONGTEXT NOT NULL,
    context_version BIGINT NOT NULL DEFAULT 0,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    
    -- Indexes for performance
    INDEX idx_updated_at (updated_at),
    INDEX idx_version (context_version)
);

-- Add comment for clarity
ALTER TABLE workflow_context COMMENT = 'Stores WorkflowContext: state + step results + versioning';
