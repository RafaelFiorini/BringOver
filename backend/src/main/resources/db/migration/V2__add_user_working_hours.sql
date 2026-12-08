ALTER TABLE users
    ADD COLUMN work_start_time TIME NULL AFTER max_uncontacted_leads,
    ADD COLUMN work_end_time TIME NULL AFTER work_start_time,
    ADD COLUMN work_timezone VARCHAR(50) NOT NULL DEFAULT 'America/Sao_Paulo' AFTER work_end_time;
