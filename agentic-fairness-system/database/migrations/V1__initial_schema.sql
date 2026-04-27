CREATE TABLE workflows (
    id BIGSERIAL PRIMARY KEY,
    workflow_id UUID UNIQUE NOT NULL,
    status VARCHAR(50) NOT NULL DEFAULT 'PENDING',
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    completed_at TIMESTAMP,
    dataset_path VARCHAR(255) NOT NULL,
    model_path VARCHAR(255),
    protected_attributes TEXT NOT NULL,
    target_column VARCHAR(100) NOT NULL,
    error_message TEXT
);

CREATE INDEX idx_workflow_status ON workflows(status);
CREATE INDEX idx_workflow_created ON workflows(created_at);

CREATE TABLE metrics_results (
    id BIGSERIAL PRIMARY KEY,
    workflow_id BIGINT NOT NULL REFERENCES workflows(id) ON DELETE CASCADE,
    agent_name VARCHAR(100) NOT NULL,
    metric_name VARCHAR(150) NOT NULL,
    metric_value DOUBLE PRECISION,
    threshold_value DOUBLE PRECISION,
    passed_threshold BOOLEAN,
    affected_groups TEXT,
    computed_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    metadata_json TEXT
);

CREATE INDEX idx_metrics_workflow ON metrics_results(workflow_id);
CREATE INDEX idx_metrics_agent ON metrics_results(agent_name);
