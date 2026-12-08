package app.bringover.domain.user.dto;

import app.bringover.domain.user.Role;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.LocalTime;

public record UpdateUserRequest(
        @Size(min = 1, max = 150)
        String fullName,

        @Pattern(regexp = "^\\+[1-9]\\d{7,14}$", message = "Phone must be valid E.164 format (e.g. +5511999999999)")
        String phoneE164,

        Role role,
        Long managerId,
        Boolean clearManager,

        @Min(value = 0, message = "maxUncontactedLeads must be >= 0")
        @Max(value = 1000, message = "maxUncontactedLeads must be <= 1000")
        Integer maxUncontactedLeads,

        LocalTime workStartTime,
        LocalTime workEndTime,

        @Size(max = 50)
        String workTimezone
) {
}
