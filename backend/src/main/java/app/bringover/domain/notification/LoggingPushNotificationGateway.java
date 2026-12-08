package app.bringover.domain.notification;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

@Component
public class LoggingPushNotificationGateway implements PushNotificationGateway {

    private static final Logger log = LoggerFactory.getLogger(LoggingPushNotificationGateway.class);

    @Override
    public void sendPush(Long userId, NotificationEvent event) {
        log.debug("Push notification queued for user {}: [{}] {}", userId, event.type(), event.title());
    }
}
