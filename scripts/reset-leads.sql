-- ============================================================================
-- BringOver CRM — Limpar base de leads (mantém usuários, permissões e regras)
-- ============================================================================
-- ATENÇÃO: Apaga TODOS os leads, interações, alertas de duplicidade,
-- jobs de automação e notificações. NÃO apaga users, permissions,
-- role_permissions, platform_settings nem business_rules.
-- ============================================================================

SET FOREIGN_KEY_CHECKS = 0;

TRUNCATE TABLE lead_duplicate_matches;
TRUNCATE TABLE lead_interactions;
TRUNCATE TABLE automation_jobs;
TRUNCATE TABLE notifications;
TRUNCATE TABLE leads;

SET FOREIGN_KEY_CHECKS = 1;

-- Conferência rápida após limpeza
SELECT
    (SELECT COUNT(*) FROM leads) AS leads_count,
    (SELECT COUNT(*) FROM users) AS users_count,
    (SELECT COUNT(*) FROM business_rules) AS rules_count;
