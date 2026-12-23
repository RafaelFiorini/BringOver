package app.bringover.config;

import app.bringover.domain.permission.AccessLevel;
import app.bringover.domain.permission.Permission;
import app.bringover.domain.permission.PermissionRepository;
import app.bringover.domain.permission.RolePermission;
import app.bringover.domain.permission.RolePermissionRepository;
import app.bringover.domain.user.AvailabilityStatus;
import app.bringover.domain.user.Role;
import app.bringover.domain.user.User;
import app.bringover.domain.user.UserRepository;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
public class RbacDataSeeder implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(RbacDataSeeder.class);

    private record PermissionSeed(
            String code,
            String screenKey,
            String name,
            String description,
            Map<Role, AccessLevel> grants
    ) {
    }

    private static final List<PermissionSeed> DEFAULT_SEEDS = List.of(
            new PermissionSeed(
                    "SCREEN_SETTINGS",
                    "settings",
                    "Configurações e Integrações",
                    "Chaves de API, webhooks Meta/Google e parâmetros globais do sistema",
                    Map.of(Role.ADMIN, AccessLevel.FULL, Role.MANAGER, AccessLevel.READ_ONLY)
            ),
            new PermissionSeed(
                    "SCREEN_USERS",
                    "users",
                    "Usuários e Equipes",
                    "Gestão de perfis, equipes, turnos e disponibilidade de corretores",
                    Map.of(Role.ADMIN, AccessLevel.FULL, Role.MANAGER, AccessLevel.TEAM, Role.BROKER, AccessLevel.OWN)
            ),
            new PermissionSeed(
                    "SCREEN_ROUTING_RULES",
                    "routing_rules",
                    "Regras de Roteamento e SLA",
                    "Configuração de regras dinâmicas de distribuição, SLA e reengajamento",
                    Map.of(Role.ADMIN, AccessLevel.FULL, Role.MANAGER, AccessLevel.TEAM, Role.BROKER, AccessLevel.READ_ONLY)
            ),
            new PermissionSeed(
                    "SCREEN_LEADS_INGESTION",
                    "leads_ingestion",
                    "Ingestão de Leads",
                    "Cadastro manual e importação em lote via CSV/XML",
                    Map.of(Role.ADMIN, AccessLevel.FULL, Role.MANAGER, AccessLevel.FULL, Role.BROKER, AccessLevel.OWN)
            ),
            new PermissionSeed(
                    "SCREEN_LEADS_PIPELINE",
                    "leads_pipeline",
                    "Pipeline e Gestão de Leads",
                    "Visualização, funil Kanban, timeline de interações e atendimento",
                    Map.of(Role.ADMIN, AccessLevel.FULL, Role.MANAGER, AccessLevel.TEAM, Role.BROKER, AccessLevel.OWN)
            ),
            new PermissionSeed(
                    "SCREEN_LEADS_REASSIGN",
                    "leads_reassign",
                    "Reatribuição de Leads",
                    "Transferência manual de leads entre corretores ou solicitação de repasse",
                    Map.of(Role.ADMIN, AccessLevel.FULL, Role.MANAGER, AccessLevel.TEAM, Role.BROKER, AccessLevel.OWN)
            ),
            new PermissionSeed(
                    "SCREEN_WHATSAPP_TEMPLATES",
                    "whatsapp_templates",
                    "Templates WhatsApp",
                    "Configuração, aprovação e uso de templates HSM da WhatsApp Cloud API",
                    Map.of(Role.ADMIN, AccessLevel.FULL, Role.MANAGER, AccessLevel.TEAM, Role.BROKER, AccessLevel.READ_ONLY)
            ),
            new PermissionSeed(
                    "SCREEN_ANALYTICS",
                    "analytics",
                    "Analytics e Relatórios de SLA",
                    "Métricas de conversão, tempo médio de resposta e quebras de SLA",
                    Map.of(Role.ADMIN, AccessLevel.FULL, Role.MANAGER, AccessLevel.TEAM, Role.BROKER, AccessLevel.OWN)
            )
    );

    private final PermissionRepository permissionRepository;
    private final RolePermissionRepository rolePermissionRepository;
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    private final boolean permissionsSeedEnabled;
    private final boolean adminSeedEnabled;
    private final String adminName;
    private final String adminEmail;
    private final String adminPhone;
    private final String adminPassword;

    public RbacDataSeeder(
            PermissionRepository permissionRepository,
            RolePermissionRepository rolePermissionRepository,
            UserRepository userRepository,
            PasswordEncoder passwordEncoder,
            @Value("${app.bootstrap.permissions.enabled:true}") boolean permissionsSeedEnabled,
            @Value("${app.bootstrap.admin.enabled:true}") boolean adminSeedEnabled,
            @Value("${app.bootstrap.admin.full-name:System Administrator}") String adminName,
            @Value("${app.bootstrap.admin.email:admin@bringover.app}") String adminEmail,
            @Value("${app.bootstrap.admin.phone:+5511999999999}") String adminPhone,
            @Value("${app.bootstrap.admin.password:Admin@123456}") String adminPassword
    ) {
        this.permissionRepository = permissionRepository;
        this.rolePermissionRepository = rolePermissionRepository;
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.permissionsSeedEnabled = permissionsSeedEnabled;
        this.adminSeedEnabled = adminSeedEnabled;
        this.adminName = adminName;
        this.adminEmail = adminEmail;
        this.adminPhone = adminPhone;
        this.adminPassword = adminPassword;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (permissionsSeedEnabled) {
            seedPermissionsAndRoles();
        }
        if (adminSeedEnabled) {
            seedInitialAdmin();
        }
    }

    public void seedPermissionsAndRoles() {
        for (PermissionSeed seed : DEFAULT_SEEDS) {
            Permission permission = permissionRepository.findByCode(seed.code())
                    .orElseGet(Permission::new);
            permission.setCode(seed.code());
            permission.setScreenKey(seed.screenKey());
            permission.setName(seed.name());
            permission.setDescription(seed.description());
            Permission savedPermission = permissionRepository.save(permission);

            for (Map.Entry<Role, AccessLevel> entry : seed.grants().entrySet()) {
                Role role = entry.getKey();
                AccessLevel level = entry.getValue();
                RolePermission link = rolePermissionRepository
                        .findByRoleAndPermissionId(role, savedPermission.getId())
                        .orElseGet(RolePermission::new);
                link.setRole(role);
                link.setPermission(savedPermission);
                link.setAccessLevel(level);
                rolePermissionRepository.save(link);
            }
        }
        log.info("RBAC DataSeeder verified {} screen permissions across ADMIN, MANAGER, and BROKER roles.", DEFAULT_SEEDS.size());
    }

    private void seedInitialAdmin() {
        if (userRepository.existsByRole(Role.ADMIN)) {
            return;
        }
        String normalizedEmail = adminEmail.trim().toLowerCase();
        if (userRepository.existsByEmailIgnoreCase(normalizedEmail)) {
            return;
        }

        User admin = new User();
        admin.setFullName(adminName);
        admin.setEmail(normalizedEmail);
        admin.setPhoneE164(adminPhone);
        admin.setPasswordHash(passwordEncoder.encode(adminPassword));
        admin.setMustChangePassword(true);
        admin.setRole(Role.ADMIN);
        admin.setActive(true);
        admin.setAvailabilityStatus(AvailabilityStatus.OFFLINE);
        admin.setMaxUncontactedLeads(0);

        userRepository.save(admin);
        log.info("Bootstrapped initial ADMIN user: {}", normalizedEmail);
    }
}
