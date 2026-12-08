package app.bringover.domain.notification;

import app.bringover.security.UserPrincipal;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

@RestController
@RequestMapping("/api/notifications")
@Tag(name = "Notifications", description = "Real-time Server-Sent Events (SSE) notifications for web and mobile clients")
public class NotificationController {

    private final RealtimeNotificationService notificationService;

    public NotificationController(RealtimeNotificationService notificationService) {
        this.notificationService = notificationService;
    }

    @Operation(summary = "Subscribe to real-time SSE notifications for the authenticated user")
    @GetMapping(value = "/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter stream(@AuthenticationPrincipal UserPrincipal actor) {
        return notificationService.subscribe(actor.getId());
    }
}
