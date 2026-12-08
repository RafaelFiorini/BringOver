package app.bringover.domain.user.dto;

import app.bringover.domain.user.AvailabilityStatus;
import app.bringover.domain.user.Role;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.LocalTime;

public record CreateUserRequest(
        @NotBlank(message = "Full name is required")
        @Size(max = 150)
        String fullName,

        @NotBlank(message = "Email is required")
        @Email(message = "Invalid email format")
        @Size(max = 150)
        String email,

        @NotBlank(message = "Phone in E.164 format is required")
        @Pattern(regexp = "^\\+[1-9]\\d{7,14}$", message = "Phone must be valid E.164 format (e.g. +5511999999999)")
        String phoneE164,

        @NotBlank(message = "Password is required")
        @Size(min = 8, max = 100, message = "Password must be between 8 and 100 characters")
        String password,

        @NotNull(message = "Role is required")
        Role role,

        Long managerId,

        AvailabilityStatus availabilityStatus,

        @Min(value = 0, message = "maxUncontactedLeads must be >= 0")
        @Max(value = 1000, message = "maxUncontactedLeads must be <= 1000")
        Integer maxUncontactedLeads,

        LocalTime workStartTime,
        LocalTime workEndTime,

        @Size(max = 50)
        String workTimezone
) {
}
