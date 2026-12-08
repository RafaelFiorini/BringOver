package app.bringover.auth;

import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import app.bringover.domain.user.Role;
import app.bringover.domain.user.User;
import app.bringover.support.ApiTestSupport;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

class AuthApiTest extends ApiTestSupport {

    private String loginBody(String email, String password) {
        return """
                {"email":"%s","password":"%s"}""".formatted(email, password);
    }

    @Test
    void loginReturnsTokenPairAndScreenPermissionsForRole() throws Exception {
        newUser("corretor@bringover.app", Role.BROKER, null);

        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(loginBody("Corretor@BringOver.app", PASSWORD)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tokenType").value("Bearer"))
                .andExpect(jsonPath("$.accessToken").isNotEmpty())
                .andExpect(jsonPath("$.refreshToken").isNotEmpty())
                .andExpect(jsonPath("$.user.role").value("BROKER"))
                .andExpect(jsonPath("$.permissions[*].screenKey").value(hasItem("leads_pipeline")))
                .andExpect(jsonPath("$.permissions[*].screenKey").value(not(hasItem("settings"))));
    }

    @Test
    void wrongPasswordIsRejectedWith401() throws Exception {
        newUser("corretor@bringover.app", Role.BROKER, null);

        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(loginBody("corretor@bringover.app", "errada123")))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void inactiveUserCannotLogin() throws Exception {
        User u = newUser("inativo@bringover.app", Role.BROKER, null);
        u.setActive(false);
        userRepository.save(u);

        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(loginBody("inativo@bringover.app", PASSWORD)))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void invalidLoginPayloadReturns400WithFieldErrors() throws Exception {
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(loginBody("nao-e-email", "")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.email").exists())
                .andExpect(jsonPath("$.errors.password").exists());
    }

    @Test
    void meRequiresTokenAndReturnsCurrentUser() throws Exception {
        User manager = newUser("gerente@bringover.app", Role.MANAGER, null);

        mvc.perform(get("/api/auth/me")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/auth/me").header("Authorization", "Bearer lixo.invalido.token"))
                .andExpect(status().isUnauthorized());
        mvc.perform(get("/api/auth/me").header("Authorization", bearer(manager)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("gerente@bringover.app"));
    }

    @Test
    void refreshTokenIssuesNewPairButAccessTokenCannotBeUsedAsRefresh() throws Exception {
        newUser("corretor@bringover.app", Role.BROKER, null);
        String login = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(loginBody("corretor@bringover.app", PASSWORD)))
                .andReturn().getResponse().getContentAsString();
        String refresh = JsonPath.read(login, "$.refreshToken");
        String access = JsonPath.read(login, "$.accessToken");

        mvc.perform(post("/api/auth/refresh").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"" + refresh + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").isNotEmpty());

        mvc.perform(post("/api/auth/refresh").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"" + access + "\"}"))
                .andExpect(status().isUnauthorized());

        // and a refresh token must not authenticate API calls
        mvc.perform(get("/api/auth/me").header("Authorization", "Bearer " + refresh))
                .andExpect(status().isUnauthorized());
    }
}
