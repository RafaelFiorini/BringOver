package app.bringover.lead;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import app.bringover.domain.user.Role;
import app.bringover.domain.user.User;
import app.bringover.support.ApiTestSupport;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

class LeadApiTest extends ApiTestSupport {

    private User admin;
    private User managerA;
    private User managerB;
    private User brokerA1;
    private User brokerA2;
    private User brokerB1;

    @BeforeEach
    void setupUsers() {
        admin = newUser("admin.leads@bringover.app", Role.ADMIN, null);
        managerA = newUser("gerente.a.leads@bringover.app", Role.MANAGER, null);
        managerB = newUser("gerente.b.leads@bringover.app", Role.MANAGER, null);
        brokerA1 = newUser("corretor.a1.leads@bringover.app", Role.BROKER, managerA);
        brokerA2 = newUser("corretor.a2.leads@bringover.app", Role.BROKER, managerA);
        brokerB1 = newUser("corretor.b1.leads@bringover.app", Role.BROKER, managerB);
    }

    @Test
    void brokerCanCreateLeadWithOnlyNameAndPhoneAndGetsAutoAssignedWithSla() throws Exception {
        mvc.perform(post("/api/leads")
                        .header("Authorization", bearer(brokerA1))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"fullName":"Maria Silva","phone":"(11) 98765-4321"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.lead.fullName").value("Maria Silva"))
                .andExpect(jsonPath("$.lead.phoneE164").value("+5511987654321"))
                .andExpect(jsonPath("$.lead.status").value("NEW"))
                .andExpect(jsonPath("$.lead.assignedBroker.id").value(brokerA1.getId()))
                .andExpect(jsonPath("$.lead.slaDeadlineAt").isNotEmpty())
                .andExpect(jsonPath("$.lead.duplicateStatus").value("NONE"))
                .andExpect(jsonPath("$.duplicateAlert.pendingReview").value(false));
    }

    @Test
    void duplicatePhoneForCoupleIsAllowedFlaggedAndResolvableAsSameHousehold() throws Exception {
        String firstBody = mvc.perform(post("/api/leads")
                        .header("Authorization", bearer(brokerA1))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"fullName":"Maria Silva","phone":"(11) 98765-4321"}
                                """))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        Number firstLeadId = JsonPath.read(firstBody, "$.lead.id");

        String secondBody = mvc.perform(post("/api/leads")
                        .header("Authorization", bearer(brokerA1))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"fullName":"Joao Silva","phone":"11987654321"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.lead.phoneE164").value("+5511987654321"))
                .andExpect(jsonPath("$.lead.duplicateStatus").value("PENDING_REVIEW"))
                .andExpect(jsonPath("$.duplicateAlert.pendingReview").value(true))
                .andExpect(jsonPath("$.duplicateAlert.message", containsString("Maria Silva")))
                .andExpect(jsonPath("$.duplicateAlert.matches", hasSize(1)))
                .andExpect(jsonPath("$.duplicateAlert.matches[0].matchField").value("PHONE"))
                .andExpect(jsonPath("$.duplicateAlert.matches[0].relatedLeadId").value(firstLeadId.longValue()))
                .andExpect(jsonPath("$.duplicateAlert.matches[0].resolution").value("PENDING"))
                .andReturn().getResponse().getContentAsString();

        Number secondLeadId = JsonPath.read(secondBody, "$.lead.id");
        Number matchId = JsonPath.read(secondBody, "$.duplicateAlert.matches[0].matchId");

        // Opening the older lead also surfaces the duplicate alert
        mvc.perform(get("/api/leads/" + firstLeadId.longValue())
                        .header("Authorization", bearer(brokerA1)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.duplicateAlert.pendingReview").value(true))
                .andExpect(jsonPath("$.duplicateAlert.matches[0].relatedLeadName").value("Joao Silva"));

        // Broker classifies the alert as SAME_HOUSEHOLD
        mvc.perform(patch("/api/leads/" + secondLeadId.longValue() + "/duplicates/" + matchId.longValue())
                        .header("Authorization", bearer(brokerA1))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"resolution":"SAME_HOUSEHOLD","note":"Marido da Maria"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.lead.duplicateStatus").value("REVIEWED"))
                .andExpect(jsonPath("$.duplicateAlert.pendingReview").value(false))
                .andExpect(jsonPath("$.duplicateAlert.matches[0].resolution").value("SAME_HOUSEHOLD"))
                .andExpect(jsonPath("$.duplicateAlert.matches[0].resolutionNote").value("Marido da Maria"));

        // Timeline recorded both DUPLICATE_FLAGGED and DUPLICATE_RESOLVED
        mvc.perform(get("/api/leads/" + secondLeadId.longValue() + "/interactions")
                        .header("Authorization", bearer(brokerA1)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[*].type", hasItem("DUPLICATE_FLAGGED")))
                .andExpect(jsonPath("$.content[*].type", hasItem("DUPLICATE_RESOLVED")));
    }

    @Test
    void activeContactStampsFirstContactAndAutoTransitionsNewToContacted() throws Exception {
        String created = mvc.perform(post("/api/leads")
                        .header("Authorization", bearer(brokerA1))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"fullName":"Carlos Souza","phone":"+5511977771111"}
                                """))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        Number leadId = JsonPath.read(created, "$.lead.id");

        // A NOTE does not count as active contact
        mvc.perform(post("/api/leads/" + leadId.longValue() + "/interactions")
                        .header("Authorization", bearer(brokerA1))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"type":"NOTE","description":"Lead veio da campanha de cobertura"}
                                """))
                .andExpect(status().isCreated());

        mvc.perform(get("/api/leads/" + leadId.longValue()).header("Authorization", bearer(brokerA1)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.lead.status").value("NEW"))
                .andExpect(jsonPath("$.lead.firstContactAt").isEmpty());

        // A CALL stamps firstContactAt and moves NEW -> CONTACTED
        mvc.perform(post("/api/leads/" + leadId.longValue() + "/interactions")
                        .header("Authorization", bearer(brokerA1))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"type":"CALL","description":"Conversamos sobre 3 quartos no Centro"}
                                """))
                .andExpect(status().isCreated());

        mvc.perform(get("/api/leads/" + leadId.longValue()).header("Authorization", bearer(brokerA1)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.lead.status").value("CONTACTED"))
                .andExpect(jsonPath("$.lead.firstContactAt").isNotEmpty())
                .andExpect(jsonPath("$.lead.lastInteractionAt").isNotEmpty());
    }

    @Test
    void rbacScopeAndManagerReassignmentWorkProperly() throws Exception {
        // Broker A1 creates lead
        String bodyA = mvc.perform(post("/api/leads")
                        .header("Authorization", bearer(brokerA1))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"fullName":"Lead Time A","phone":"11966660001"}
                                """))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        Number leadAId = JsonPath.read(bodyA, "$.lead.id");

        // Broker B1 creates lead
        String bodyB = mvc.perform(post("/api/leads")
                        .header("Authorization", bearer(brokerB1))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"fullName":"Lead Time B","phone":"11966660002"}
                                """))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        Number leadBId = JsonPath.read(bodyB, "$.lead.id");

        // Broker A1 cannot see Broker B1's lead
        mvc.perform(get("/api/leads/" + leadBId.longValue()).header("Authorization", bearer(brokerA1)))
                .andExpect(status().isForbidden());

        // Manager A sees Lead A but NOT Lead B
        mvc.perform(get("/api/leads/" + leadAId.longValue()).header("Authorization", bearer(managerA)))
                .andExpect(status().isOk());
        mvc.perform(get("/api/leads/" + leadBId.longValue()).header("Authorization", bearer(managerA)))
                .andExpect(status().isForbidden());

        // Broker cannot reassign
        mvc.perform(patch("/api/leads/" + leadAId.longValue() + "/assign")
                        .header("Authorization", bearer(brokerA1))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"brokerId\":" + brokerA2.getId() + "}"))
                .andExpect(status().isForbidden());

        // Manager A can reassign Lead A to Broker A2 (same team), but NOT to Broker B1
        mvc.perform(patch("/api/leads/" + leadAId.longValue() + "/assign")
                        .header("Authorization", bearer(managerA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"brokerId\":" + brokerB1.getId() + "}"))
                .andExpect(status().isForbidden());

        mvc.perform(patch("/api/leads/" + leadAId.longValue() + "/assign")
                        .header("Authorization", bearer(managerA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"brokerId\":" + brokerA2.getId() + ",\"reason\":\"Cobertura de férias\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.lead.assignedBroker.id").value(brokerA2.getId()));

        // Admin sees both leads and can search by phone digits
        mvc.perform(get("/api/leads?q=966660002").header("Authorization", bearer(admin)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].fullName").value("Lead Time B"));
    }

    @Test
    void invalidPhoneReturns400AndMissingRequiredFieldsFailValidation() throws Exception {
        mvc.perform(post("/api/leads")
                        .header("Authorization", bearer(brokerA1))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"fullName":"","phone":""}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.fullName").exists())
                .andExpect(jsonPath("$.errors.phone").exists());

        mvc.perform(post("/api/leads")
                        .header("Authorization", bearer(brokerA1))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"fullName":"Teste","phone":"123"}
                                """))
                .andExpect(status().isBadRequest());
    }
}
