package app.bringover.domain.auth;

import java.util.Map;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/**
 * Validates Google Identity Services ID tokens against Google's official tokeninfo endpoint,
 * ensuring the token signature is valid, unexpired, and issued for this application's client ID.
 */
@Component
public class HttpGoogleTokenVerifier implements GoogleTokenVerifier {

    private static final Logger log = LoggerFactory.getLogger(HttpGoogleTokenVerifier.class);

    private final RestClient restClient;
    private final String clientId;

    public HttpGoogleTokenVerifier(
            @Value("${app.auth.google.client-id:}") String clientId,
            @Value("${app.auth.google.tokeninfo-url:https://oauth2.googleapis.com/tokeninfo}") String tokenInfoUrl
    ) {
        this.clientId = clientId == null ? "" : clientId.trim();
        this.restClient = RestClient.builder().baseUrl(tokenInfoUrl).build();
    }

    @Override
    public Optional<GoogleIdentity> verify(String idToken) {
        if (clientId.isBlank() || idToken == null || idToken.isBlank()) {
            return Optional.empty();
        }
        try {
            Map<String, Object> body = restClient.get()
                    .uri(uriBuilder -> uriBuilder.queryParam("id_token", idToken.trim()).build())
                    .retrieve()
                    .body(new ParameterizedTypeReference<>() {});

            if (body == null) {
                return Optional.empty();
            }

            String aud = asString(body.get("aud"));
            if (!clientId.equals(aud)) {
                log.warn("Rejected Google ID token with mismatched audience.");
                return Optional.empty();
            }

            String sub = asString(body.get("sub"));
            String email = asString(body.get("email"));
            boolean emailVerified = "true".equalsIgnoreCase(asString(body.get("email_verified")));
            String name = asString(body.get("name"));

            if (sub == null || sub.isBlank() || email == null || email.isBlank()) {
                return Optional.empty();
            }

            return Optional.of(new GoogleIdentity(sub, email.trim().toLowerCase(), emailVerified, name));
        } catch (Exception ex) {
            log.warn("Google ID token verification failed: {}", ex.getMessage());
            return Optional.empty();
        }
    }

    private String asString(Object value) {
        return value == null ? null : value.toString();
    }
}
