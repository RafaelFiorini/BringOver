package app.bringover.rules;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import app.bringover.domain.lead.LeadRepository;
import app.bringover.domain.lead.LeadStatus;
import app.bringover.domain.user.AvailabilityStatus;
import app.bringover.domain.user.Role;
import app.bringover.domain.user.User;
import app.bringover.support.ApiTestSupport;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;

class RuleEngineApiTest extends ApiTestSupport {

    @Autowired private LeadRepository leadRepository;

    private User admin;
    private User managerA;
    private User managerB;
    private User brokerA1;
    private User brokerA2;
    private User brokerB1;

    @BeforeEach
    void setupTeam() {
        admin = newUser("admin.rules@bringover.app", Role.ADMIN, null);
        managerA = newUser("gerente.a.rules@bringover.app", Role.MANAGER, null);
        managerB = newUser("gerente.b.rules@bringover.app", Role.MANAGER, null);
        brokerA1 = newUser("corretor.a1.rules@bringover.app", Role.BROKER, managerA);
        brokerA2 = newUser("corretor.a2.rules@bringover.app", Role.BROKER, managerA);
        brokerB1 = newUser("corretor.b1.rules@bringover.app", Role.BROKER, managerB);
    }

    @Test
    void rbacEnforcesReadOnlyForBrokerAndTeamScopeForManager() throws Exception {
        String ownTeamRule = """
                {
                  "name": "Time A Round Robin",
                  "ruleCategory": "ROUTING",
                  "priority": 50,
                  "conditionsJson": {},
                  "actionsJson": {"strategy": "ROUND_ROBIN", "target_user_ids": [%d, %d], "sla_minutes": 45}
                }
                """.formatted(brokerA1.getId(), brokerA2.getId());

        // Broker cannot create rules
        mvc.perform(post("/api/rules")
                        .header("Authorization", bearer(brokerA1))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(ownTeamRule))
                .andExpect(status().isForbidden());

        // Manager A can create rule for own team
        String created = mvc.perform(post("/api/rules")
                        .header("Authorization", bearer(managerA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(ownTeamRule))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value("Time A Round Robin"))
                .andReturn().getResponse().getContentAsString();
        Number ruleId = JsonPath.read(created, "$.id");

        // Manager A cannot target broker from Manager B's team
        String crossTeamRule = """
                {
                  "name": "Regra Invalida",
                  "ruleCategory": "ROUTING",
                  "conditionsJson": {},
                  "actionsJson": {"strategy": "ROUND_ROBIN", "target_user_ids": [%d]}
                }
                """.formatted(brokerB1.getId());
        mvc.perform(post("/api/rules")
                        .header("Authorization", bearer(managerA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(crossTeamRule))
                .andExpect(status().isForbidden());

        // Broker can read rules
        mvc.perform(get("/api/rules").header("Authorization", bearer(brokerA1)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)));

        // Manager cannot delete; Admin can delete
        mvc.perform(delete("/api/rules/" + ruleId.longValue()).header("Authorization", bearer(managerA)))
                .andExpect(status().isForbidden());
        mvc.perform(delete("/api/rules/" + ruleId.longValue()).header("Authorization", bearer(admin)))
                .andExpect(status().isNoContent());
    }

    @Test
    void priorityRuleBeatsCatchAllAndRoundRobinAlternatesFairlyRespectingCapAndAvailability() throws Exception {
        // High-value rule (priority 10): budget >= 800k goes to brokerB1
        createRule(admin, """
                {
                  "name": "Alto Padrao",
                  "ruleCategory": "ROUTING",
                  "priority": 10,
                  "conditionsJson": {"budget_min": 800000},
                  "actionsJson": {"strategy": "ROUND_ROBIN", "target_user_ids": [%d], "sla_minutes": 30}
                }
                """.formatted(brokerB1.getId()));

        // Catch-all rule (priority 100): Round-Robin between brokerA1 and brokerA2
        createRule(admin, """
                {
                  "name": "Geral Round Robin",
                  "ruleCategory": "ROUTING",
                  "priority": 100,
                  "conditionsJson": {},
                  "actionsJson": {"strategy": "ROUND_ROBIN", "target_user_ids": [%d, %d], "sla_minutes": 60}
                }
                """.formatted(brokerA1.getId(), brokerA2.getId()));

        // 1. High-value lead goes to brokerB1
        mvc.perform(post("/api/leads")
                        .header("Authorization", bearer(admin))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"fullName":"Cliente Luxo","phone":"11955550001","budgetMax":1200000}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.lead.assignedBroker.id").value(brokerB1.getId()))
                .andExpect(jsonPath("$.lead.slaDeadlineAt").isNotEmpty());

        // 2. Regular leads alternate brokerA1 -> brokerA2
        mvc.perform(post("/api/leads")
                        .header("Authorization", bearer(admin))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"fullName":"Cliente 1","phone":"11955550002","budgetMax":400000}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.lead.assignedBroker.id").value(brokerA1.getId()));

        mvc.perform(post("/api/leads")
                        .header("Authorization", bearer(admin))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"fullName":"Cliente 2","phone":"11955550003","budgetMax":400000}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.lead.assignedBroker.id").value(brokerA2.getId()));

        // 3. Cap brokerA1 at 1 uncontacted lead (already has 1) -> next lead must skip brokerA1 and go to brokerA2
        brokerA1.setMaxUncontactedLeads(1);
        userRepository.save(brokerA1);

        mvc.perform(post("/api/leads")
                        .header("Authorization", bearer(admin))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"fullName":"Cliente 3","phone":"11955550004"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.lead.assignedBroker.id").value(brokerA2.getId()));

        // 4. Mark brokerA2 BUSY -> no eligible broker in Geral rule -> stays unassigned
        brokerA2.setAvailabilityStatus(AvailabilityStatus.BUSY);
        userRepository.save(brokerA2);

        mvc.perform(post("/api/leads")
                        .header("Authorization", bearer(admin))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"fullName":"Cliente Fila","phone":"11955550005"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.lead.assignedBroker").isEmpty());
    }

    @Test
    void weightedStrategyAndManualQueueAndWebFormAutoRoutingWork() throws Exception {
        // Manual queue for region "Litoral"
        createRule(admin, """
                {
                  "name": "Fila Manual Litoral",
                  "ruleCategory": "ROUTING",
                  "priority": 10,
                  "conditionsJson": {"region": ["Litoral"]},
                  "actionsJson": {"strategy": "MANUAL_QUEUE"}
                }
                """);

        // Weighted routing: brokerA1 weight 3, brokerA2 weight 1
        createRule(admin, """
                {
                  "name": "Ponderado",
                  "ruleCategory": "ROUTING",
                  "priority": 50,
                  "conditionsJson": {},
                  "actionsJson": {
                    "strategy": "WEIGHTED",
                    "target_user_ids": [%d, %d],
                    "weights": {"%d": 3, "%d": 1},
                    "sla_minutes": 60
                  }
                }
                """.formatted(brokerA1.getId(), brokerA2.getId(), brokerA1.getId(), brokerA2.getId()));

        // Litoral lead stays unassigned
        mvc.perform(post("/api/leads")
                        .header("Authorization", bearer(admin))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"fullName":"Lead Praia","phone":"11944440001","targetRegion":"Litoral Norte"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.lead.assignedBroker").isEmpty());

        // Web form lead gets auto-routed to brokerA1 (lowest ratio 1/3 < 1/1)
        String wfResp = mvc.perform(post("/api/public/leads/web-form")
                        .header("X-API-Key", "bringover-dev-webform-key")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"fullName":"Lead Site","phone":"11944440002","targetRegion":"Centro"}
                                """))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        Number wfId = JsonPath.read(wfResp, "$.id");

        var routedLead = leadRepository.findById(wfId.longValue()).orElseThrow();
        assertThat(routedLead.getAssignedBroker()).isNotNull();
        assertThat(routedLead.getAssignedBroker().getId()).isEqualTo(brokerA1.getId());
    }

    @Test
    void stickyBrokerKeepsSamePhoneWithActiveOrWonLeadButRotatesAfterLostOrDormant() throws Exception {
        createRule(admin, """
                {
                  "name": "Round Robin Geral",
                  "ruleCategory": "ROUTING",
                  "priority": 100,
                  "conditionsJson": {},
                  "actionsJson": {"strategy": "ROUND_ROBIN", "target_user_ids": [%d, %d], "sla_minutes": 60}
                }
                """.formatted(brokerA1.getId(), brokerA2.getId()));

        // 1st lead with phone -> assigned to brokerA1 via Round-Robin
        String firstResp = mvc.perform(post("/api/leads")
                        .header("Authorization", bearer(admin))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"fullName":"Carlos Ad 1","phone":"11955551234","campaignName":"Meta A"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.lead.assignedBroker.id").value(brokerA1.getId()))
                .andReturn().getResponse().getContentAsString();
        long firstId = ((Number) JsonPath.read(firstResp, "$.lead.id")).longValue();

        // 2nd lead with SAME phone while 1st is NEW -> sticks to brokerA1 (NOT brokerA2)
        String secondResp = mvc.perform(post("/api/leads")
                        .header("Authorization", bearer(admin))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"fullName":"Carlos Ad 2","phone":"11955551234","campaignName":"Meta B"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.lead.assignedBroker.id").value(brokerA1.getId()))
                .andExpect(jsonPath("$.duplicateAlert.pendingReview").value(true))
                .andReturn().getResponse().getContentAsString();
        long secondId = ((Number) JsonPath.read(secondResp, "$.lead.id")).longValue();

        // Mark 1st as WON and 2nd as LOST -> 3rd lead with same phone STILL sticks to brokerA1 because of WON
        var first = leadRepository.findById(firstId).orElseThrow();
        first.setStatus(LeadStatus.WON);
        leadRepository.save(first);
        var second = leadRepository.findById(secondId).orElseThrow();
        second.setStatus(LeadStatus.LOST);
        leadRepository.save(second);

        String thirdResp = mvc.perform(post("/api/leads")
                        .header("Authorization", bearer(admin))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"fullName":"Carlos Ad 3 (Apos Ganho)","phone":"11955551234","campaignName":"Google C"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.lead.assignedBroker.id").value(brokerA1.getId()))
                .andReturn().getResponse().getContentAsString();
        long thirdId = ((Number) JsonPath.read(thirdResp, "$.lead.id")).longValue();

        // Now mark 1st as LOST and 3rd as DORMANT -> no active/won leads left, so 4th rotates to brokerA2!
        first.setStatus(LeadStatus.LOST);
        leadRepository.save(first);
        var third = leadRepository.findById(thirdId).orElseThrow();
        third.setStatus(LeadStatus.DORMANT);
        leadRepository.save(third);

        mvc.perform(post("/api/leads")
                        .header("Authorization", bearer(admin))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"fullName":"Carlos Ad 4 (Apos Perdido/Inativo)","phone":"11955551234","campaignName":"Portal D"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.lead.assignedBroker.id").value(brokerA2.getId()));
    }

    private void createRule(User actor, String json) throws Exception {
        mvc.perform(post("/api/rules")
                        .header("Authorization", bearer(actor))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json))
                .andExpect(status().isCreated());
    }
}
