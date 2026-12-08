CREATE TABLE platform_settings (
    id BIGINT PRIMARY KEY,
    routing_window_start TIME NOT NULL DEFAULT '07:00:00',
    routing_window_end TIME NOT NULL DEFAULT '20:00:00',
    routing_timezone VARCHAR(50) NOT NULL DEFAULT 'America/Sao_Paulo',
    allow_after_hours_if_online BOOLEAN NOT NULL DEFAULT TRUE,
    default_sla_minutes INT NOT NULL DEFAULT 60,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

INSERT INTO platform_settings (
    id, routing_window_start, routing_window_end, routing_timezone, allow_after_hours_if_online, default_sla_minutes
) VALUES (
    1, '07:00:00', '20:00:00', 'America/Sao_Paulo', TRUE, 60
);
