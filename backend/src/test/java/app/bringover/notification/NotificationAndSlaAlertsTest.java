package app.bringover.notification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItem;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import app.bringover.domain.automation.SlaMonitorService;
import app.bringover.domain.lead.Lead;
import app.bringover.domain.lead.LeadRepository;
import app.bringover.domain.lead.LeadStatus;
import app.bringover.domain.notification.NotificationRepository;
import app.bringover.domain.notification.UserDeviceTokenRepository;
import app.bringover.domain.rules.BusinessRule;
import app.bringover.domain.rules.BusinessRuleRepository;
import app.bringover.domain.rules.RuleCategory;
import app.bringover.domain.user.Role;
import app.bringover.domain.user.User;
import app.bringover.support.ApiTestSupport;
import com.jayway.jsonpath.JsonPath;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;

class NotificationAndSlaAlertsTest extends ApiTestSupport {

    @Autowired private SlaMonitorService slaMonitorService;
    @Autowired private LeadRepository leadRepository;
    @Autowired private BusinessRuleRepository ruleRepository;
    @Autowired private NotificationRepository notificationRepository;
    @Autowired private UserDeviceTokenRepository deviceTokenRepository;

    @Test
    void slaWarningBreachReassignAndEscalationPersistNotificationsInInbox() throws Exception {
        User admin = newUser("admin.notif@bringover.app", Role.ADMIN, null);
        User manager = newUser("gerente.notif@bringover.app", Role.MANAGER, null);
        User broker1 = newUser("corretor1.notif@bringover.app", Role.BROKER, manager);
        User broker2 = newUser("corretor2.notif@bringover.app", Role.BROKER, manager);

        BusinessRule rule = new BusinessRule();
        rule.setName("SLA Alertas");
        rule.setRuleCategory(RuleCategory.SLA_REASSIGNMENT);
        rule.setPriority(10);
        rule.setConditionsJson(Map.of());
        rule.setActionsJson(Map.of(
                "timeout_minutes", 30,
                "max_reassignments", 1,
                "fallback_manager_id", manager.getId(),
                "target_user_ids", List.of(broker1.getId(), broker2.getId())
        ));
        rule.setCreatedBy(admin);
        ruleRepository.save(rule);

        // Lead with 10 min remaining -> triggers SLA_WARNING once
        Lead lead = new Lead();
        lead.setFullName("Lead Aviso SLA");
        lead.setPhoneE164("+5511977774444");
        lead.setStatus(LeadStatus.NEW);
        lead.setAssignedBroker(broker1);
        lead.setAssignedAt(Instant.now().minus(20, ChronoUnit.MINUTES));
        lead.setSlaDeadlineAt(Instant.now().plus(10, ChronoUnit.MINUTES));
        lead = leadRepository.save(lead);

        assertThat(slaMonitorService.processBreachedSlas().warningsSent()).isEqualTo(1);
        // Running again does not spam warning
        assertThat(slaMonitorService.processBreachedSlas().warningsSent()).isZero();

        // Expire SLA -> reassigns to broker2 and notifies both broker1 (SLA_BREACHED) and broker2 (SLA_REASSIGNED)
        lead.setSlaDeadlineAt(Instant.now().minus(1, ChronoUnit.MINUTES));
        leadRepository.save(lead);
        assertThat(slaMonitorService.processBreachedSlas().reassignedCount()).isEqualTo(1);

        // Expire again -> escalates to manager and notifies manager (SLA_ESCALATED)
        Lead updated = leadRepository.findById(lead.getId()).orElseThrow();
        updated.setSlaDeadlineAt(Instant.now().minus(1, ChronoUnit.MINUTES));
        leadRepository.save(updated);
        assertThat(slaMonitorService.processBreachedSlas().escalatedCount()).isEqualTo(1);

        // Broker 1 inbox has SLA_WARNING + SLA_BREACHED (2 unread)
        String inboxJson = mvc.perform(get("/api/notifications").header("Authorization", bearer(broker1)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.unreadCount").value(2))
                .andExpect(jsonPath("$.items[*].type", hasItem("SLA_WARNING")))
                .andExpect(jsonPath("$.items[*].type", hasItem("SLA_BREACHED")))
                .andReturn().getResponse().getContentAsString();
        Number firstNotifId = JsonPath.read(inboxJson, "$.items[0].id");

        // Mark one read -> unreadCount becomes 1
        mvc.perform(patch("/api/notifications/" + firstNotifId.longValue() + "/read")
                        .header("Authorization", bearer(broker1)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.read").value(true));

        mvc.perform(post("/api/notifications/read-all").header("Authorization", bearer(broker1)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.markedRead").value(1));

        // Broker 2 received SLA_REASSIGNED; Manager received SLA_ESCALATED
        mvc.perform(get("/api/notifications").header("Authorization", bearer(broker2)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[*].type", hasItem("SLA_REASSIGNED")));

        mvc.perform(get("/api/notifications").header("Authorization", bearer(manager)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[*].type", hasItem("SLA_ESCALATED")));

        assertThat(notificationRepository.count()).isGreaterThanOrEqualTo(4);
    }

    @Test
    void mobileDeviceTokenCanBeRegisteredAndUnregistered() throws Exception {
        User broker = newUser("mobile.notif@bringover.app", Role.BROKER, null);

        mvc.perform(post("/api/notifications/devices")
                        .header("Authorization", bearer(broker))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"token":"fcm-token-android-123","platform":"ANDROID","deviceName":"Pixel 8"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.platform").value("ANDROID"))
                .andExpect(jsonPath("$.active").value(true));

        assertThat(deviceTokenRepository.findAllByUserIdAndActiveTrue(broker.getId())).hasSize(1);

        mvc.perform(delete("/api/notifications/devices/fcm-token-android-123")
                        .header("Authorization", bearer(broker)))
                .andExpect(status().isNoContent());

        assertThat(deviceTokenRepository.findAllByUserIdAndActiveTrue(broker.getId())).isEmpty();
    }
}
