package app.bringover.domain.user.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ResetPasswordRequest(
        @NotBlank(message = "Temporary password is required")
        @Size(min = 8, max = 100, message = "Temporary password must be between 8 and 100 characters")
        String temporaryPassword
) {
}
