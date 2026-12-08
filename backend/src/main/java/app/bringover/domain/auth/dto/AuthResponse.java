package app.bringover.domain.auth.dto;

import app.bringover.domain.permission.dto.ScreenPermissionResponse;
import app.bringover.domain.user.dto.UserResponse;
import java.util.List;

public record AuthResponse(
        String tokenType,
        String accessToken,
        String refreshToken,
        long expiresInMs,
        UserResponse user,
        List<ScreenPermissionResponse> permissions
) {
    public static AuthResponse of(
            String accessToken,
            String refreshToken,
            long expiresInMs,
            UserResponse user,
            List<ScreenPermissionResponse> permissions
    ) {
        return new AuthResponse("Bearer", accessToken, refreshToken, expiresInMs, user, permissions);
    }
}
