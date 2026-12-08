package app.bringover.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import app.bringover.domain.automation.AutomationJob;
import app.bringover.domain.automation.AutomationJobRepository;
import app.bringover.domain.automation.AutomationJobStatus;
import app.bringover.domain.automation.AutomationJobType;
import app.bringover.domain.automation.WhatsAppDispatchWorker;
import app.bringover.domain.lead.Lead;
import app.bringover.domain.lead.LeadRepository;
import app.bringover.domain.lead.LeadSource;
import app.bringover.domain.lead.LeadStatus;
import app.bringover.domain.lead.timeline.InteractionType;
import app.bringover.domain.lead.timeline.LeadInteractionRepository;
import app.bringover.domain.rules.BusinessRule;
import app.bringover.domain.rules.BusinessRuleRepository;
import app.bringover.domain.rules.RuleCategory;
import app.bringover.domain.user.Role;
import app.bringover.domain.user.User;
import app.bringover.domain.user.UserRepository;
import app.bringover.integration.meta.MetaSignatureVerifier;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class IntegrationsApiTest {

    @Autowired private MockMvc mvc;
    @Autowired private MetaSignatureVerifier signatureVerifier;
    @Autowired private WhatsAppDispatchWorker dispatchWorker;
    @Autowired private LeadRepository leadRepository;
    @Autowired private LeadInteractionRepository interactionRepository;
    @Autowired private AutomationJobRepository jobRepository;
    @Autowired private BusinessRuleRepository ruleRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private PasswordEncoder passwordEncoder;

    private User admin;
    private User broker;

    @BeforeEach
    void setup() {
        cleanup();
        admin = saveUser("admin.int@bringover.app", Role.ADMIN);
        broker = saveUser("corretor.int@bringover.app", Role.BROKER);
    }

    @AfterEach
    void cleanup() {
        jobRepository.deleteAll();
        interactionRepository.deleteAll();
        leadRepository.deleteAll();
        ruleRepository.deleteAll();
        userRepository.deleteAll();
    }

    @Test
    void metaLeadWebhookVerifiesChallengeAndSignatureAndIngestsLead() throws Exception {
        mvc.perform(get("/api/webhooks/meta/leads")
                        .param("hub.mode", "subscribe")
                        .param("hub.verify_token", "wrong")
                        .param("hub.challenge", "12345"))
                .andExpect(status().isUnauthorized());

        mvc.perform(get("/api/webhooks/meta/leads")
                        .param("hub.mode", "subscribe")
                        .param("hub.verify_token", "bringover-dev-meta-verify")
                        .param("hub.challenge", "challenge-ok"))
                .andExpect(status().isOk())
                .andExpect(content().string("challenge-ok"));

        String body = """
                {
                  "entry": [{
                    "changes": [{
                      "value": {
                        "leadgen_id": "meta-lg-9001",
                        "campaign_name": "Meta Lancamento Jardins",
                        "field_data": [
                          {"name": "full_name", "values": ["Gabriel Mendes"]},
                          {"name": "phone_number", "values": ["(11) 97777-8899"]},
                          {"name": "email", "values": ["gabriel@example.com"]},
                          {"name": "city", "values": ["Jardins"]}
                        ]
                      }
                    }]
                  }]
                }
                """;
        byte[] raw = body.getBytes(StandardCharsets.UTF_8);

        // Invalid signature rejected
        mvc.perform(post("/api/webhooks/meta/leads")
                        .header("X-Hub-Signature-256", "sha256=deadbeef")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(raw))
                .andExpect(status().isUnauthorized());

        // Valid HMAC-SHA256 signature accepted
        String sig = "sha256=" + signatureVerifier.computeHmacSha256Hex(raw);
        mvc.perform(post("/api/webhooks/meta/leads")
                        .header("X-Hub-Signature-256", sig)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(raw))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ingestedCount").value(1));

        List<Lead> leads = leadRepository.findAll();
        assertThat(leads).hasSize(1);
        assertThat(leads.get(0).getSource()).isEqualTo(LeadSource.META_ADS);
        assertThat(leads.get(0).getPhoneE164()).isEqualTo("+5511977778899");
        assertThat(leads.get(0).getExternalId()).isEqualTo("meta-lg-9001");
    }

    @Test
    void googleAdsWebhookValidatesKeyAndIngestsLead() throws Exception {
        String badPayload = """
                {"google_key":"invalid","user_column_data":[]}
                """;
        mvc.perform(post("/api/webhooks/google-ads")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(badPayload))
                .andExpect(status().isUnauthorized());

        String validPayload = """
                {
                  "google_key": "bringover-dev-google-key",
                  "lead_id": "gads-555",
                  "campaign_id": 888111,
                  "user_column_data": [
                    {"column_id": "FULL_NAME", "string_value": "Renata Dias"},
                    {"column_id": "PHONE_NUMBER", "string_value": "11966667788"},
                    {"column_id": "EMAIL", "string_value": "renata@example.com"},
                    {"column_id": "CITY", "string_value": "Pinheiros"}
                  ]
                }
                """;

        mvc.perform(post("/api/webhooks/google-ads")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(validPayload))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.received").value(true))
                .andExpect(jsonPath("$.leadId").isNumber());

        List<Lead> leads = leadRepository.findAll();
        assertThat(leads).hasSize(1);
        assertThat(leads.get(0).getSource()).isEqualTo(LeadSource.GOOGLE_ADS);
        assertThat(leads.get(0).getPhoneE164()).isEqualTo("+5511966667788");
    }

    @Test
    void whatsappOutboundWorkerDispatchesAndInboundWebhookReactivatesDormantLeadAndUpdatesStatus() throws Exception {
        Lead dormant = new Lead();
        dormant.setFullName("Marcos Pereira");
        dormant.setPhoneE164("+5511955551234");
        dormant.setTargetRegion("Vila Mariana");
        dormant.setStatus(LeadStatus.DORMANT);
        dormant.setAssignedBroker(broker);
        dormant = leadRepository.save(dormant);

        BusinessRule rule = new BusinessRule();
        rule.setName("Reengajamento 30d");
        rule.setRuleCategory(RuleCategory.INACTIVITY_FOLLOWUP);
        rule.setConditionsJson(Map.of());
        rule.setActionsJson(Map.of("inactive_days", 30, "whatsapp_template", "reengagement_30d"));
        rule.setCreatedBy(admin);
        rule = ruleRepository.save(rule);

        AutomationJob dueJob = new AutomationJob();
        dueJob.setLead(dormant);
        dueJob.setRule(rule);
        dueJob.setJobType(AutomationJobType.WHATSAPP_DISPATCH);
        dueJob.setStepNumber(1);
        dueJob.setTemplateName("reengagement_30d");
        dueJob.setScheduledFor(Instant.now().minus(1, ChronoUnit.MINUTES));
        dueJob.setStatus(AutomationJobStatus.PENDING);
        dueJob = jobRepository.save(dueJob);

        // Another future pending job (Step 2) that should be cancelled once the lead replies
        AutomationJob futureJob = new AutomationJob();
        futureJob.setLead(dormant);
        futureJob.setRule(rule);
        futureJob.setJobType(AutomationJobType.WHATSAPP_DISPATCH);
        futureJob.setStepNumber(2);
        futureJob.setTemplateName("reengagement_60d");
        futureJob.setScheduledFor(Instant.now().plus(30, ChronoUnit.DAYS));
        futureJob.setStatus(AutomationJobStatus.PENDING);
        futureJob = jobRepository.save(futureJob);

        // 1. Outbound worker sends due job in dry-run mode
        var dispatch = dispatchWorker.processDueDispatches();
        assertThat(dispatch.sentCount()).isEqualTo(1);

        AutomationJob sentJob = jobRepository.findById(dueJob.getId()).orElseThrow();
        assertThat(sentJob.getStatus()).isEqualTo(AutomationJobStatus.COMPLETED);
        assertThat(sentJob.getExternalMessageId()).startsWith("wamid.dryrun.");

        // 2. WhatsApp webhook receives delivery status ("read") + inbound reply from customer
        String waWebhook = """
                {
                  "entry": [{
                    "changes": [{
                      "value": {
                        "statuses": [
                          {"id": "%s", "status": "read"}
                        ],
                        "messages": [
                          {"id": "wamid.in.999", "from": "5511955551234", "text": {"body": "Sim, ainda tenho interesse!"}}
                        ]
                      }
                    }]
                  }]
                }
                """.formatted(sentJob.getExternalMessageId());
        byte[] raw = waWebhook.getBytes(StandardCharsets.UTF_8);
        String sig = "sha256=" + signatureVerifier.computeHmacSha256Hex(raw);

        mvc.perform(post("/api/webhooks/meta/whatsapp")
                        .header("X-Hub-Signature-256", sig)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(raw))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.messagesProcessed").value(1))
                .andExpect(jsonPath("$.statusesProcessed").value(1));

        // Lead transitioned DORMANT -> CONTACTED
        Lead updatedLead = leadRepository.findById(dormant.getId()).orElseThrow();
        assertThat(updatedLead.getStatus()).isEqualTo(LeadStatus.CONTACTED);
        assertThat(updatedLead.getLastInteractionAt()).isNotNull();

        // Future Step 2 pending job was cancelled
        AutomationJob cancelledJob = jobRepository.findById(futureJob.getId()).orElseThrow();
        assertThat(cancelledJob.getStatus()).isEqualTo(AutomationJobStatus.CANCELLED);

        // Delivery status was updated on Step 1 job
        AutomationJob readJob = jobRepository.findById(dueJob.getId()).orElseThrow();
        assertThat(readJob.getPayloadJson()).containsEntry("deliveryStatus", "read");

        // Timeline has both WHATSAPP_OUT and WHATSAPP_IN
        var interactions = interactionRepository.findAllByLeadIdAndTypeIn(
                dormant.getId(), List.of(InteractionType.WHATSAPP_OUT, InteractionType.WHATSAPP_IN)
        );
        assertThat(interactions).hasSize(2);
    }

    private User saveUser(String email, Role role) {
        User u = new User();
        u.setFullName(email.substring(0, email.indexOf('@')));
        u.setEmail(email);
        u.setPhoneE164("+5511999990000");
        u.setPasswordHash(passwordEncoder.encode("Senha@12345"));
        u.setRole(role);
        return userRepository.save(u);
    }
}
