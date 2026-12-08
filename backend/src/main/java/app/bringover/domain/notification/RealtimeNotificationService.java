package app.bringover.domain.notification;

import app.bringover.common.exception.ResourceNotFoundException;
import java.io.IOException;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

@Service
public class RealtimeNotificationService {

    private static final Logger log = LoggerFactory.getLogger(RealtimeNotificationService.class);
    private static final long SSE_TIMEOUT_MS = 30 * 60 * 1000L;

    public record NotificationItem(
            Long id,
            String type,
            String title,
            String message,
            Long leadId,
            boolean read,
            Instant readAt,
            Instant createdAt,
            Map<String, Object> metadata
    ) {
        static NotificationItem from(Notification n) {
            return new NotificationItem(
                    n.getId(),
                    n.getType(),
                    n.getTitle(),
                    n.getMessage(),
                    n.getLeadId(),
                    n.isRead(),
                    n.getReadAt(),
                    n.getCreatedAt(),
                    n.getMetadata()
            );
        }
    }

    public record NotificationInbox(long unreadCount, List<NotificationItem> items) {
    }

    public record DeviceTokenResponse(Long id, String token, DevicePlatform platform, String deviceName, boolean active) {
        static DeviceTokenResponse from(UserDeviceToken d) {
            return new DeviceTokenResponse(d.getId(), d.getToken(), d.getPlatform(), d.getDeviceName(), d.isActive());
        }
    }

    private final Map<Long, List<SseEmitter>> emittersByUser = new ConcurrentHashMap<>();
    private final NotificationRepository notificationRepository;
    private final UserDeviceTokenRepository deviceTokenRepository;
    private final PushNotificationGateway pushGateway;
    private final Clock clock;

    public RealtimeNotificationService(
            NotificationRepository notificationRepository,
            UserDeviceTokenRepository deviceTokenRepository,
            PushNotificationGateway pushGateway,
            Clock clock
    ) {
        this.notificationRepository = notificationRepository;
        this.deviceTokenRepository = deviceTokenRepository;
        this.pushGateway = pushGateway;
        this.clock = clock;
    }

    public SseEmitter subscribe(Long userId) {
        SseEmitter emitter = new SseEmitter(SSE_TIMEOUT_MS);
        emittersByUser.computeIfAbsent(userId, k -> new CopyOnWriteArrayList<>()).add(emitter);

        Runnable cleanup = () -> removeEmitter(userId, emitter);
        emitter.onCompletion(cleanup);
        emitter.onTimeout(cleanup);
        emitter.onError(ex -> cleanup.run());

        try {
            emitter.send(SseEmitter.event().name("connected").data("ok"));
        } catch (IOException ex) {
            cleanup.run();
        }
        return emitter;
    }

    @Transactional
    public void notifyUser(Long userId, NotificationEvent event) {
        if (userId == null) return;

        Notification entity = new Notification();
        entity.setUserId(userId);
        entity.setLeadId(event.leadId());
        entity.setType(event.type());
        entity.setTitle(event.title());
        entity.setMessage(event.message());
        entity.setMetadata(event.metadata());
        entity.setCreatedAt(event.createdAt() != null ? event.createdAt() : Instant.now(clock));
        Notification saved = notificationRepository.save(entity);

        NotificationItem item = NotificationItem.from(saved);

        List<SseEmitter> userEmitters = emittersByUser.get(userId);
        if (userEmitters != null) {
            for (SseEmitter emitter : userEmitters) {
                try {
                    emitter.send(SseEmitter.event().name(item.type()).data(item));
                } catch (IOException ex) {
                    removeEmitter(userId, emitter);
                }
            }
        }

        try {
            pushGateway.sendPush(userId, event);
        } catch (Exception ex) {
            log.warn("Push notification failed for user {}: {}", userId, ex.getMessage());
        }
    }

    @Transactional(readOnly = true)
    public NotificationInbox getInbox(Long userId, int limit) {
        int safeLimit = Math.max(1, Math.min(limit, 100));
        long unread = notificationRepository.countByUserIdAndReadFalse(userId);
        List<NotificationItem> items = notificationRepository
                .findByUserIdOrderByCreatedAtDescIdDesc(userId, PageRequest.of(0, safeLimit))
                .stream()
                .map(NotificationItem::from)
                .toList();
        return new NotificationInbox(unread, items);
    }

    @Transactional
    public NotificationItem markAsRead(Long userId, Long notificationId) {
        Notification notification = notificationRepository.findById(notificationId)
                .orElseThrow(() -> new ResourceNotFoundException("Notification not found: " + notificationId));
        if (!Objects.equals(notification.getUserId(), userId)) {
            throw new AccessDeniedException("Cannot access another user's notification.");
        }
        if (!notification.isRead()) {
            notification.setRead(true);
            notification.setReadAt(Instant.now(clock));
            notification = notificationRepository.save(notification);
        }
        return NotificationItem.from(notification);
    }

    @Transactional
    public int markAllAsRead(Long userId) {
        return notificationRepository.markAllReadByUserId(userId, Instant.now(clock));
    }

    @Transactional
    public DeviceTokenResponse registerDevice(Long userId, String token, DevicePlatform platform, String deviceName) {
        String cleanToken = token.trim();
        Instant now = Instant.now(clock);
        UserDeviceToken device = deviceTokenRepository.findByToken(cleanToken)
                .orElseGet(UserDeviceToken::new);
        device.setUserId(userId);
        device.setToken(cleanToken);
        device.setPlatform(platform);
        device.setDeviceName(deviceName != null && !deviceName.isBlank() ? deviceName.trim() : null);
        device.setActive(true);
        device.setLastSeenAt(now);
        return DeviceTokenResponse.from(deviceTokenRepository.save(device));
    }

    @Transactional
    public void unregisterDevice(Long userId, String token) {
        deviceTokenRepository.findByToken(token.trim()).ifPresent(device -> {
            if (Objects.equals(device.getUserId(), userId)) {
                device.setActive(false);
                deviceTokenRepository.save(device);
            }
        });
    }

    private void removeEmitter(Long userId, SseEmitter emitter) {
        List<SseEmitter> list = emittersByUser.get(userId);
        if (list != null) {
            list.remove(emitter);
            if (list.isEmpty()) {
                emittersByUser.remove(userId);
            }
        }
    }
}
