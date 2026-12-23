package app.bringover.user;

import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import app.bringover.domain.user.Role;
import app.bringover.domain.user.User;
import app.bringover.support.ApiTestSupport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

class UserRbacApiTest extends ApiTestSupport {

    private User admin;
    private User managerA;
    private User managerB;
    private User brokerA1;
    private User brokerB1;

    @BeforeEach
    void team() {
        admin = newUser("admin@bringover.app", Role.ADMIN, null);
        managerA = newUser("gerente.a@bringover.app", Role.MANAGER, null);
        managerB = newUser("gerente.b@bringover.app", Role.MANAGER, null);
        brokerA1 = newUser("corretor.a1@bringover.app", Role.BROKER, managerA);
        brokerB1 = newUser("corretor.b1@bringover.app", Role.BROKER, managerB);
    }

    private String newBrokerJson(String email, String role) {
        return """
                {"fullName":"Novo","email":"%s","phoneE164":"+5511977776666",
                 "password":"Senha@12345","role":"%s"}""".formatted(email, role);
    }

    @Test
    void adminSeesEveryone() throws Exception {
        mvc.perform(get("/api/users").header("Authorization", bearer(admin)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(5)));
    }

    @Test
    void managerSeesOnlyHimselfAndOwnTeam() throws Exception {
        mvc.perform(get("/api/users").header("Authorization", bearer(managerA)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].email",
                        containsInAnyOrder("gerente.a@bringover.app", "corretor.a1@bringover.app")));

        mvc.perform(get("/api/users/" + brokerB1.getId()).header("Authorization", bearer(managerA)))
                .andExpect(status().isForbidden());
    }

    @Test
    void brokerCannotListUsersButCanSeeOwnProfile() throws Exception {
        mvc.perform(get("/api/users").header("Authorization", bearer(brokerA1)))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/users/" + brokerA1.getId()).header("Authorization", bearer(brokerA1)))
                .andExpect(status().isOk());
        mvc.perform(get("/api/users/" + brokerB1.getId()).header("Authorization", bearer(brokerA1)))
                .andExpect(status().isForbidden());
    }

    @Test
    void managerCreatesBrokersIntoOwnTeamOnly() throws Exception {
        mvc.perform(post("/api/users").header("Authorization", bearer(managerA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(newBrokerJson("novo.corretor@bringover.app", "BROKER")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.managerId").value(managerA.getId()))
                .andExpect(jsonPath("$.role").value("BROKER"));

        mvc.perform(post("/api/users").header("Authorization", bearer(managerA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(newBrokerJson("novo.gerente@bringover.app", "MANAGER")))
                .andExpect(status().isForbidden());
    }

    @Test
    void brokerCannotCreateUsersAndDuplicateEmailIsRejected() throws Exception {
        mvc.perform(post("/api/users").header("Authorization", bearer(brokerA1))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(newBrokerJson("x@bringover.app", "BROKER")))
                .andExpect(status().isForbidden());

        mvc.perform(post("/api/users").header("Authorization", bearer(admin))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(newBrokerJson("corretor.a1@bringover.app", "BROKER")))
                .andExpect(status().isUnprocessableEntity());
    }

    @Test
    void availabilityToggleRespectsScope() throws Exception {
        String busy = "{\"availabilityStatus\":\"BUSY\"}";

        mvc.perform(patch("/api/users/" + brokerA1.getId() + "/availability")
                        .header("Authorization", bearer(brokerA1))
                        .contentType(MediaType.APPLICATION_JSON).content(busy))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.availabilityStatus").value("BUSY"));

        mvc.perform(patch("/api/users/" + brokerB1.getId() + "/availability")
                        .header("Authorization", bearer(brokerA1))
                        .contentType(MediaType.APPLICATION_JSON).content(busy))
                .andExpect(status().isForbidden());

        mvc.perform(patch("/api/users/" + brokerA1.getId() + "/availability")
                        .header("Authorization", bearer(managerA))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"availabilityStatus\":\"OFFLINE\"}"))
                .andExpect(status().isOk());
    }

    @Test
    void brokerCannotRaiseOwnCapacityOrChangeRole() throws Exception {
        mvc.perform(patch("/api/users/" + brokerA1.getId()).header("Authorization", bearer(brokerA1))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"maxUncontactedLeads\":99}"))
                .andExpect(status().isForbidden());
        mvc.perform(patch("/api/users/" + brokerA1.getId()).header("Authorization", bearer(brokerA1))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"role\":\"ADMIN\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void invalidWorkingHoursAreRejected() throws Exception {
        mvc.perform(patch("/api/users/" + brokerA1.getId()).header("Authorization", bearer(managerA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"workStartTime\":\"18:00\",\"workEndTime\":\"09:00\"}"))
                .andExpect(status().isUnprocessableEntity());
    }

    @Test
    void deactivatingForcesOfflineAndSelfDeactivationIsBlocked() throws Exception {
        mvc.perform(patch("/api/users/" + brokerA1.getId() + "/status").header("Authorization", bearer(managerA))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"active\":false}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(false))
                .andExpect(jsonPath("$.availabilityStatus").value("OFFLINE"));

        mvc.perform(patch("/api/users/" + brokerB1.getId() + "/status").header("Authorization", bearer(managerA))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"active\":false}"))
                .andExpect(status().isForbidden());

        mvc.perform(patch("/api/users/" + admin.getId() + "/status").header("Authorization", bearer(admin))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"active\":false}"))
                .andExpect(status().isUnprocessableEntity());
    }

    @Test
    void changePasswordRequiresCurrentPassword() throws Exception {
        mvc.perform(post("/api/users/me/password").header("Authorization", bearer(brokerA1))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"currentPassword\":\"errada\",\"newPassword\":\"NovaSenha@1\"}"))
                .andExpect(status().isUnprocessableEntity());
        mvc.perform(post("/api/users/me/password").header("Authorization", bearer(brokerA1))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"currentPassword\":\"" + PASSWORD + "\",\"newPassword\":\"NovaSenha@1\"}"))
                .andExpect(status().isNoContent());
    }

    @Test
    void firstAccessMustChangePasswordAndAdminResetFlow() throws Exception {
        // Newly created user starts with mustChangePassword = true
        mvc.perform(post("/api/users").header("Authorization", bearer(admin))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"fullName":"Corretor Novo","email":"novo.pass@bringover.app","phoneE164":"+5511988887777","password":"TempPass@123","role":"BROKER","managerId":%d}
                                """.formatted(managerA.getId())))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.mustChangePassword").value(true));

        // Manager resets brokerA1's password -> mustChangePassword becomes true
        mvc.perform(post("/api/users/" + brokerA1.getId() + "/reset-password").header("Authorization", bearer(managerA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"temporaryPassword\":\"TempReset@99\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.mustChangePassword").value(true));

        // Broker changes own password -> mustChangePassword becomes false
        mvc.perform(post("/api/users/me/password").header("Authorization", bearer(brokerA1))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"currentPassword\":\"TempReset@99\",\"newPassword\":\"Definitiva@2026\"}"))
                .andExpect(status().isNoContent());

        mvc.perform(get("/api/auth/me").header("Authorization", bearer(brokerA1)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.mustChangePassword").value(false));

        // Manager cannot reset broker from another team
        mvc.perform(post("/api/users/" + brokerB1.getId() + "/reset-password").header("Authorization", bearer(managerA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"temporaryPassword\":\"TempReset@99\"}"))
                .andExpect(status().isForbidden());
    }
}
