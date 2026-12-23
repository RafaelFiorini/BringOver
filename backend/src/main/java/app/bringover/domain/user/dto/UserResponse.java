package app.bringover.domain.user.dto;

import app.bringover.domain.user.AvailabilityStatus;
import app.bringover.domain.user.Role;
import app.bringover.domain.user.User;
import java.time.Instant;
import java.time.LocalTime;

public record UserResponse(
        Long id,
        String fullName,
        String email,
        String phoneE164,
        Role role,
        Long managerId,
        boolean active,
        boolean mustChangePassword,
        AvailabilityStatus availabilityStatus,
        int maxUncontactedLeads,
        LocalTime workStartTime,
        LocalTime workEndTime,
        String workTimezone,
        Instant lastAssignedAt,
        Instant createdAt,
        Instant updatedAt
) {
    public static UserResponse from(User user) {
        return new UserResponse(
                user.getId(),
                user.getFullName(),
                user.getEmail(),
                user.getPhoneE164(),
                user.getRole(),
                user.getManagerId(),
                user.isActive(),
                user.isMustChangePassword(),
                user.getAvailabilityStatus(),
                user.getMaxUncontactedLeads(),
                user.getWorkStartTime(),
                user.getWorkEndTime(),
                user.getWorkTimezone(),
                user.getLastAssignedAt(),
                user.getCreatedAt(),
                user.getUpdatedAt()
        );
    }
}
