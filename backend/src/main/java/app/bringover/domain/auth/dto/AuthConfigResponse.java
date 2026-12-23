package app.bringover.domain.auth.dto;

public record AuthConfigResponse(
        boolean googleLoginEnabled,
        String googleClientId
) {
}
