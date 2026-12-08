CREATE INDEX idx_rules_category_active_priority
    ON business_rules (rule_category, is_active, priority);
