package app.bringover.domain.notification;

import java.time.Instant;
import java.util.Map;

public record NotificationEvent(
        String type,
        String title,
        String message,
        Long leadId,
        Long targetUserId,
        Instant createdAt,
        Map<String, Object> metadata
) {
}
