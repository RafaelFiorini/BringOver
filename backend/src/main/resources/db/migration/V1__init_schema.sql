-- 1. Users, Roles & Broker Profiles
CREATE TABLE users (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    full_name VARCHAR(150) NOT NULL,
    email VARCHAR(150) NOT NULL UNIQUE,
    phone_e164 VARCHAR(20) NOT NULL,
    password_hash VARCHAR(255) NULL,
    oauth_provider VARCHAR(50) NULL,
    oauth_subject_id VARCHAR(150) NULL,
    role ENUM('ADMIN', 'MANAGER', 'BROKER') NOT NULL DEFAULT 'BROKER',
    manager_id BIGINT NULL,
    is_active BOOLEAN NOT NULL DEFAULT TRUE,
    availability_status ENUM('ONLINE', 'BUSY', 'OFFLINE') NOT NULL DEFAULT 'ONLINE',
    max_uncontacted_leads INT NOT NULL DEFAULT 10,
    last_assigned_at TIMESTAMP NULL,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT fk_user_manager FOREIGN KEY (manager_id) REFERENCES users(id) ON DELETE SET NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 2. Leads Core Entity
CREATE TABLE leads (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    external_id VARCHAR(100) NULL,
    full_name VARCHAR(150) NOT NULL,
    email VARCHAR(150) NULL,
    phone_e164 VARCHAR(20) NOT NULL,
    source ENUM('WEB_FORM', 'CSV_IMPORT', 'XML_FEED', 'META_ADS', 'GOOGLE_ADS', 'PORTAL', 'MANUAL') NOT NULL,
    campaign_name VARCHAR(150) NULL,
    property_interest_type VARCHAR(100) NULL,
    target_region VARCHAR(100) NULL,
    budget_min DECIMAL(15, 2) NULL,
    budget_max DECIMAL(15, 2) NULL,
    status ENUM('NEW', 'CONTACTED', 'QUALIFIED', 'VISIT_SCHEDULED', 'NEGOTIATION', 'WON', 'LOST', 'DORMANT') NOT NULL DEFAULT 'NEW',
    assigned_broker_id BIGINT NULL,
    assigned_at TIMESTAMP NULL,
    first_contact_at TIMESTAMP NULL,
    last_interaction_at TIMESTAMP NULL,
    sla_deadline_at TIMESTAMP NULL,
    reassignment_count INT NOT NULL DEFAULT 0,
    raw_payload JSON NULL,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    INDEX idx_lead_phone (phone_e164),
    INDEX idx_lead_status_sla (status, sla_deadline_at),
    INDEX idx_lead_last_interaction (status, last_interaction_at),
    CONSTRAINT fk_lead_broker FOREIGN KEY (assigned_broker_id) REFERENCES users(id) ON DELETE SET NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 3. Lead Interaction & Audit Timeline
CREATE TABLE lead_interactions (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    lead_id BIGINT NOT NULL,
    actor_user_id BIGINT NULL,
    interaction_type ENUM('CREATED', 'ASSIGNED', 'REASSIGNED', 'STATUS_CHANGE', 'CALL', 'WHATSAPP_OUT', 'WHATSAPP_IN', 'NOTE', 'SLA_BREACH') NOT NULL,
    description TEXT NOT NULL,
    metadata JSON NULL,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_interaction_lead FOREIGN KEY (lead_id) REFERENCES leads(id) ON DELETE CASCADE,
    CONSTRAINT fk_interaction_user FOREIGN KEY (actor_user_id) REFERENCES users(id) ON DELETE SET NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 4. Dynamic Business Rules (Routing, SLA & Follow-Up Policies)
CREATE TABLE business_rules (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    name VARCHAR(120) NOT NULL,
    rule_category ENUM('ROUTING', 'SLA_REASSIGNMENT', 'INACTIVITY_FOLLOWUP') NOT NULL,
    priority INT NOT NULL DEFAULT 100,
    is_active BOOLEAN NOT NULL DEFAULT TRUE,
    conditions_json JSON NOT NULL,
    actions_json JSON NOT NULL,
    created_by BIGINT NOT NULL,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT fk_rule_creator FOREIGN KEY (created_by) REFERENCES users(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 5. Automated Message Queue & Execution Log
CREATE TABLE automation_jobs (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    lead_id BIGINT NOT NULL,
    rule_id BIGINT NOT NULL,
    job_type ENUM('SLA_CHECK', 'WHATSAPP_DISPATCH') NOT NULL,
    scheduled_for TIMESTAMP NOT NULL,
    executed_at TIMESTAMP NULL,
    status ENUM('PENDING', 'PROCESSING', 'COMPLETED', 'FAILED', 'CANCELLED') NOT NULL DEFAULT 'PENDING',
    external_message_id VARCHAR(150) NULL,
    error_message TEXT NULL,
    retry_count INT NOT NULL DEFAULT 0,
    INDEX idx_jobs_pending (status, scheduled_for),
    CONSTRAINT fk_job_lead FOREIGN KEY (lead_id) REFERENCES leads(id) ON DELETE CASCADE,
    CONSTRAINT fk_job_rule FOREIGN KEY (rule_id) REFERENCES business_rules(id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
