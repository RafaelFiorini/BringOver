package app.bringover.domain.auth;

import java.util.Optional;

public interface GoogleTokenVerifier {

    record GoogleIdentity(
            String subject,
            String email,
            boolean emailVerified,
            String fullName
    ) {
    }

    Optional<GoogleIdentity> verify(String idToken);
}
