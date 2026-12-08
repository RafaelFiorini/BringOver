package app.bringover.domain.notification;

/**
 * Extension point for mobile push notifications (FCM / APNs).
 * Default implementation logs events; swap in an FCM/APNs bean when enabling mobile push.
 */
public interface PushNotificationGateway {
    void sendPush(Long userId, NotificationEvent event);
}
