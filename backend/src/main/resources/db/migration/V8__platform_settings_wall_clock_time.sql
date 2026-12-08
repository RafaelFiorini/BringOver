ALTER TABLE platform_settings
    MODIFY COLUMN routing_window_start VARCHAR(10) NOT NULL DEFAULT '07:00',
    MODIFY COLUMN routing_window_end VARCHAR(10) NOT NULL DEFAULT '20:00';

UPDATE platform_settings
SET routing_window_start = '07:00',
    routing_window_end = '20:00'
WHERE id = 1;
