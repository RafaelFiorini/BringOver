package app.bringover.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import app.bringover.domain.auth.GoogleTokenVerifier;
import app.bringover.domain.user.Role;
import app.bringover.domain.user.User;
import app.bringover.domain.user.UserRepository;
import app.bringover.support.ApiTestSupport;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

@TestPropertySource(properties = "app.auth.google.client-id=test-google-client-id")
class GoogleAuthApiTest extends ApiTestSupport {

    @MockitoBean
    private GoogleTokenVerifier googleTokenVerifier;

    @Autowired
    private UserRepository userRepository;

    @Test
    void configExposesGoogleClientIdWhenConfigured() throws Exception {
        mvc.perform(get("/api/auth/config"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.googleLoginEnabled").value(true))
                .andExpect(jsonPath("$.googleClientId").value("test-google-client-id"));
    }

    @Test
    void googleLoginAuthenticatesRegisteredEmailAndRejectsUnknownOrInactiveUsers() throws Exception {
        User broker = newUser("corretor.google@bringover.app", Role.BROKER, null);
        broker.setMustChangePassword(true);
        userRepository.save(broker);

        when(googleTokenVerifier.verify("valid-token"))
                .thenReturn(Optional.of(new GoogleTokenVerifier.GoogleIdentity(
                        "google-sub-123", "corretor.google@bringover.app", true, "Corretor Google"
                )));

        mvc.perform(post("/api/auth/google")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"idToken\":\"valid-token\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").isNotEmpty())
                .andExpect(jsonPath("$.user.email").value("corretor.google@bringover.app"))
                .andExpect(jsonPath("$.user.mustChangePassword").value(false));

        User updated = userRepository.findById(broker.getId()).orElseThrow();
        assertThat(updated.getOauthProvider()).isEqualTo("GOOGLE");
        assertThat(updated.getOauthSubjectId()).isEqualTo("google-sub-123");

        // Unknown email is rejected (no auto-signup)
        when(googleTokenVerifier.verify("unknown-email-token"))
                .thenReturn(Optional.of(new GoogleTokenVerifier.GoogleIdentity(
                        "google-sub-999", "intruso@gmail.com", true, "Intruso"
                )));
        mvc.perform(post("/api/auth/google")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"idToken\":\"unknown-email-token\"}"))
                .andExpect(status().isUnauthorized());

        // Inactive user is rejected
        broker.setActive(false);
        userRepository.save(broker);
        mvc.perform(post("/api/auth/google")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"idToken\":\"valid-token\"}"))
                .andExpect(status().isUnauthorized());
    }
}
