ALTER TABLE automation_jobs
    ADD COLUMN step_number INT NOT NULL DEFAULT 1 AFTER job_type,
    ADD COLUMN template_name VARCHAR(120) NULL AFTER step_number,
    ADD COLUMN payload_json JSON NULL AFTER template_name,
    ADD COLUMN created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP AFTER retry_count,
    ADD INDEX idx_jobs_lead_rule_step (lead_id, rule_id, step_number);
