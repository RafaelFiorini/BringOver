-- Phase 2: lead ownership, duplicate alerts (no auto-merge: same phone is common for couples)

ALTER TABLE leads
    ADD COLUMN duplicate_status ENUM('NONE', 'PENDING_REVIEW', 'REVIEWED') NOT NULL DEFAULT 'NONE' AFTER reassignment_count,
    ADD COLUMN created_by BIGINT NULL AFTER raw_payload,
    ADD INDEX idx_lead_email (email),
    ADD INDEX idx_lead_duplicate_status (duplicate_status),
    ADD INDEX idx_lead_broker_status (assigned_broker_id, status),
    ADD CONSTRAINT fk_lead_creator FOREIGN KEY (created_by) REFERENCES users(id) ON DELETE SET NULL;

ALTER TABLE lead_interactions
    MODIFY COLUMN interaction_type ENUM(
        'CREATED', 'ASSIGNED', 'REASSIGNED', 'STATUS_CHANGE', 'CALL', 'WHATSAPP_OUT', 'WHATSAPP_IN',
        'NOTE', 'SLA_BREACH', 'DUPLICATE_FLAGGED', 'DUPLICATE_RESOLVED', 'UPDATED'
    ) NOT NULL,
    ADD INDEX idx_interaction_lead_created (lead_id, created_at);

-- One row per (new lead -> pre-existing lead) match found at intake or on phone/email change
CREATE TABLE lead_duplicate_matches (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    lead_id BIGINT NOT NULL,
    matched_lead_id BIGINT NOT NULL,
    match_field ENUM('PHONE', 'EMAIL') NOT NULL,
    resolution ENUM('PENDING', 'SAME_HOUSEHOLD', 'SAME_PERSON', 'DIFFERENT_PERSON') NOT NULL DEFAULT 'PENDING',
    resolution_note VARCHAR(255) NULL,
    resolved_by BIGINT NULL,
    resolved_at TIMESTAMP NULL,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    UNIQUE KEY uk_duplicate_pair (lead_id, matched_lead_id, match_field),
    INDEX idx_duplicate_matched (matched_lead_id),
    CONSTRAINT fk_dup_lead FOREIGN KEY (lead_id) REFERENCES leads(id) ON DELETE CASCADE,
    CONSTRAINT fk_dup_matched FOREIGN KEY (matched_lead_id) REFERENCES leads(id) ON DELETE CASCADE,
    CONSTRAINT fk_dup_resolver FOREIGN KEY (resolved_by) REFERENCES users(id) ON DELETE SET NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
