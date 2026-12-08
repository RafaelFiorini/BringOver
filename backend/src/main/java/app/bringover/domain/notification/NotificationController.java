package app.bringover.domain.notification;

import app.bringover.security.UserPrincipal;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

@RestController
@RequestMapping("/api/notifications")
@Tag(name = "Notifications", description = "Real-time SSE stream, persistent notification inbox, and mobile push device tokens")
public class NotificationController {

    public record RegisterDeviceRequest(
            @NotBlank @Size(max = 255) String token,
            @NotNull DevicePlatform platform,
            @Size(max = 120) String deviceName
    ) {
    }

    private final RealtimeNotificationService notificationService;

    public NotificationController(RealtimeNotificationService notificationService) {
        this.notificationService = notificationService;
    }

    @Operation(summary = "Subscribe to real-time SSE notifications for the authenticated user")
    @GetMapping(value = "/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter stream(@AuthenticationPrincipal UserPrincipal actor) {
        return notificationService.subscribe(actor.getId());
    }

    @Operation(summary = "List persisted notifications and unread count for the authenticated user")
    @GetMapping
    public RealtimeNotificationService.NotificationInbox inbox(
            @AuthenticationPrincipal UserPrincipal actor,
            @RequestParam(defaultValue = "30") int limit
    ) {
        return notificationService.getInbox(actor.getId(), limit);
    }

    @Operation(summary = "Mark a notification as read")
    @PatchMapping("/{id}/read")
    public RealtimeNotificationService.NotificationItem markRead(
            @AuthenticationPrincipal UserPrincipal actor,
            @PathVariable Long id
    ) {
        return notificationService.markAsRead(actor.getId(), id);
    }

    @Operation(summary = "Mark all notifications as read")
    @PostMapping("/read-all")
    public Map<String, Integer> markAllRead(@AuthenticationPrincipal UserPrincipal actor) {
        int updated = notificationService.markAllAsRead(actor.getId());
        return Map.of("markedRead", updated);
    }

    @Operation(summary = "Register or refresh a mobile/web push device token (FCM/APNs)")
    @PostMapping("/devices")
    @ResponseStatus(HttpStatus.CREATED)
    public RealtimeNotificationService.DeviceTokenResponse registerDevice(
            @AuthenticationPrincipal UserPrincipal actor,
            @Valid @RequestBody RegisterDeviceRequest request
    ) {
        return notificationService.registerDevice(
                actor.getId(), request.token(), request.platform(), request.deviceName()
        );
    }

    @Operation(summary = "Unregister a push device token (e.g. on mobile logout)")
    @DeleteMapping("/devices/{token}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void unregisterDevice(
            @AuthenticationPrincipal UserPrincipal actor,
            @PathVariable String token
    ) {
        notificationService.unregisterDevice(actor.getId(), token);
    }
}
