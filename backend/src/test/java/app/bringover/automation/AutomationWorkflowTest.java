package app.bringover.automation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import app.bringover.domain.automation.AutomationJob;
import app.bringover.domain.automation.AutomationJobRepository;
import app.bringover.domain.automation.AutomationJobStatus;
import app.bringover.domain.automation.InactivityScannerService;
import app.bringover.domain.automation.SlaMonitorService;
import app.bringover.domain.lead.Lead;
import app.bringover.domain.lead.LeadRepository;
import app.bringover.domain.lead.LeadStatus;
import app.bringover.domain.rules.BusinessRule;
import app.bringover.domain.rules.BusinessRuleRepository;
import app.bringover.domain.rules.RuleCategory;
import app.bringover.domain.user.Role;
import app.bringover.domain.user.User;
import app.bringover.domain.user.UserRepository;
import app.bringover.security.JwtService;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class AutomationWorkflowTest {

    @TestConfiguration
    static class MutableClockConfig {
        static final AtomicReference<Instant> CURRENT_TIME =
                new AtomicReference<>(Instant.parse("2026-12-07T15:00:00Z")); // 12:00 America/Sao_Paulo

        @Bean
        @Primary
        Clock mutableClock() {
            return new Clock() {
                @Override
                public ZoneId getZone() { return ZoneId.of("UTC"); }
                @Override
                public Clock withZone(ZoneId zone) { return this; }
                @Override
                public Instant instant() { return CURRENT_TIME.get(); }
            };
        }
    }

    @Autowired private MockMvc mvc;
    @Autowired private SlaMonitorService slaMonitorService;
    @Autowired private InactivityScannerService inactivityScannerService;
    @Autowired private UserRepository userRepository;
    @Autowired private LeadRepository leadRepository;
    @Autowired private BusinessRuleRepository ruleRepository;
    @Autowired private AutomationJobRepository jobRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private JwtService jwtService;

    private User admin;
    private User manager;
    private User broker1;
    private User broker2;

    @BeforeEach
    void setup() {
        MutableClockConfig.CURRENT_TIME.set(Instant.parse("2026-12-07T15:00:00Z"));
        admin = saveUser("admin.auto@bringover.app", Role.ADMIN, null);
        manager = saveUser("gerente.auto@bringover.app", Role.MANAGER, null);
        broker1 = saveUser("corretor1.auto@bringover.app", Role.BROKER, manager);
        broker2 = saveUser("corretor2.auto@bringover.app", Role.BROKER, manager);
    }

    @Test
    void configurable15MinSlaReassignsToNextBrokerAndThenEscalatesToFallbackManager() {
        BusinessRule slaRule = new BusinessRule();
        slaRule.setName("SLA 15min");
        slaRule.setRuleCategory(RuleCategory.SLA_REASSIGNMENT);
        slaRule.setPriority(10);
        slaRule.setConditionsJson(Map.of());
        slaRule.setActionsJson(Map.of(
                "timeout_minutes", 15,
                "max_reassignments", 1,
                "fallback_manager_id", manager.getId(),
                "target_user_ids", List.of(broker1.getId(), broker2.getId())
        ));
        slaRule.setCreatedBy(admin);
        ruleRepository.save(slaRule);

        Instant t0 = MutableClockConfig.CURRENT_TIME.get();
        Lead lead = new Lead();
        lead.setFullName("Lead SLA");
        lead.setPhoneE164("+5511977770001");
        lead.setStatus(LeadStatus.NEW);
        lead.setAssignedBroker(broker1);
        lead.setAssignedAt(t0);
        lead.setSlaDeadlineAt(t0.plus(15, ChronoUnit.MINUTES));
        lead = leadRepository.save(lead);

        // Before 15 min -> no breach
        MutableClockConfig.CURRENT_TIME.set(t0.plus(10, ChronoUnit.MINUTES));
        assertThat(slaMonitorService.processBreachedSlas().breachedCount()).isZero();

        // At +16 min -> breaches and reassigns to broker2 (excluding broker1) with new +15 min SLA
        MutableClockConfig.CURRENT_TIME.set(t0.plus(16, ChronoUnit.MINUTES));
        var sweep1 = slaMonitorService.processBreachedSlas();
        assertThat(sweep1.breachedCount()).isEqualTo(1);
        assertThat(sweep1.reassignedCount()).isEqualTo(1);

        Lead afterFirst = leadRepository.findById(lead.getId()).orElseThrow();
        assertThat(afterFirst.getAssignedBroker().getId()).isEqualTo(broker2.getId());
        assertThat(afterFirst.getReassignmentCount()).isEqualTo(1);
        assertThat(afterFirst.getSlaDeadlineAt()).isEqualTo(t0.plus(31, ChronoUnit.MINUTES));

        // At +32 min -> max_reassignments (1) reached -> escalates to manager and clears SLA deadline
        MutableClockConfig.CURRENT_TIME.set(t0.plus(32, ChronoUnit.MINUTES));
        var sweep2 = slaMonitorService.processBreachedSlas();
        assertThat(sweep2.breachedCount()).isEqualTo(1);
        assertThat(sweep2.escalatedCount()).isEqualTo(1);

        Lead afterEscalate = leadRepository.findById(lead.getId()).orElseThrow();
        assertThat(afterEscalate.getAssignedBroker().getId()).isEqualTo(manager.getId());
        assertThat(afterEscalate.getSlaDeadlineAt()).isNull();
    }

    @Test
    void multiStepInactivityCadence7DaysThen30DaysRespectsBusinessHoursAndSkipsClosedLeads() throws Exception {
        BusinessRule cadenceRule = new BusinessRule();
        cadenceRule.setName("Cadencia 7d -> 30d");
        cadenceRule.setRuleCategory(RuleCategory.INACTIVITY_FOLLOWUP);
        cadenceRule.setPriority(10);
        cadenceRule.setConditionsJson(Map.of());
        cadenceRule.setActionsJson(Map.of(
                "exclude_statuses", List.of("WON", "LOST"),
                "window_start", "09:00",
                "window_end", "19:00",
                "timezone", "America/Sao_Paulo",
                "steps", List.of(
                        Map.of("step", 1, "after_days", 7, "whatsapp_template", "followup_7d"),
                        Map.of("step", 2, "after_days", 30, "whatsapp_template", "followup_30d")
                )
        ));
        cadenceRule.setCreatedBy(admin);
        cadenceRule = ruleRepository.save(cadenceRule);

        Instant t0 = MutableClockConfig.CURRENT_TIME.get();

        Lead activeLead = new Lead();
        activeLead.setFullName("Lead Inativo");
        activeLead.setPhoneE164("+5511966660001");
        activeLead.setStatus(LeadStatus.CONTACTED);
        activeLead.setLastInteractionAt(t0);
        activeLead = leadRepository.save(activeLead);

        Lead wonLead = new Lead();
        wonLead.setFullName("Lead Fechado");
        wonLead.setPhoneE164("+5511966660002");
        wonLead.setStatus(LeadStatus.WON);
        wonLead.setLastInteractionAt(t0);
        leadRepository.save(wonLead);

        // Day +3 -> too early
        MutableClockConfig.CURRENT_TIME.set(t0.plus(3, ChronoUnit.DAYS));
        assertThat(inactivityScannerService.scanInactiveLeads().jobsEnqueued()).isZero();

        // Day +7 at 22:00 Sao Paulo (01:00 UTC next day) -> enqueues Step 1 scheduled for 09:00 next morning
        ZoneId sp = ZoneId.of("America/Sao_Paulo");
        Instant nightDay7 = ZonedDateTime.of(2026, 12, 14, 22, 0, 0, 0, sp).toInstant();
        MutableClockConfig.CURRENT_TIME.set(nightDay7);

        var scan1 = inactivityScannerService.scanInactiveLeads();
        assertThat(scan1.jobsEnqueued()).isEqualTo(1);

        List<AutomationJob> jobs = jobRepository.findAll();
        assertThat(jobs).hasSize(1);
        AutomationJob step1Job = jobs.get(0);
        assertThat(step1Job.getStepNumber()).isEqualTo(1);
        assertThat(step1Job.getTemplateName()).isEqualTo("followup_7d");
        assertThat(step1Job.getScheduledFor().atZone(sp).toLocalTime()).isEqualTo(LocalTime.of(9, 0));

        // Running again while Step 1 is PENDING does not duplicate
        assertThat(inactivityScannerService.scanInactiveLeads().jobsEnqueued()).isZero();

        // Simulate Step 1 sent/completed on Dec 15 09:00
        Instant step1SentAt = step1Job.getScheduledFor();
        step1Job.setStatus(AutomationJobStatus.COMPLETED);
        step1Job.setExecutedAt(step1SentAt);
        jobRepository.save(step1Job);

        // +15 days after Step 1 -> too early for Step 2 (needs 30 days)
        MutableClockConfig.CURRENT_TIME.set(step1SentAt.plus(15, ChronoUnit.DAYS));
        assertThat(inactivityScannerService.scanInactiveLeads().jobsEnqueued()).isZero();

        // +31 days after Step 1 (at 11:00 SP) -> enqueues Step 2 ("followup_30d")
        MutableClockConfig.CURRENT_TIME.set(step1SentAt.plus(31, ChronoUnit.DAYS).plus(2, ChronoUnit.HOURS));
        var scan2 = inactivityScannerService.scanInactiveLeads();
        assertThat(scan2.jobsEnqueued()).isEqualTo(1);

        // Verify jobs endpoint for ADMIN/MANAGER and forbidden for BROKER
        mvc.perform(get("/api/automations/jobs").header("Authorization", "Bearer " + jwtService.generateAccessToken(broker1)))
                .andExpect(status().isForbidden());

        mvc.perform(get("/api/automations/jobs?leadId=" + activeLead.getId())
                        .header("Authorization", "Bearer " + jwtService.generateAccessToken(admin)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2));

        // Admin can also trigger manual sweep endpoint
        mvc.perform(post("/api/automations/run/sla")
                        .header("Authorization", "Bearer " + jwtService.generateAccessToken(admin)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.breachedCount").value(0));
    }

    private User saveUser(String email, Role role, User mgr) {
        User u = new User();
        u.setFullName(email.substring(0, email.indexOf('@')));
        u.setEmail(email);
        u.setPhoneE164("+5511999998888");
        u.setPasswordHash(passwordEncoder.encode("Senha@12345"));
        u.setRole(role);
        u.setManager(mgr);
        return userRepository.save(u);
    }
}
