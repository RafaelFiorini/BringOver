package app.bringover.domain.notification;

import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

@Component
public class LoggingPushNotificationGateway implements PushNotificationGateway {

    private static final Logger log = LoggerFactory.getLogger(LoggingPushNotificationGateway.class);

    private final UserDeviceTokenRepository deviceTokenRepository;

    public LoggingPushNotificationGateway(UserDeviceTokenRepository deviceTokenRepository) {
        this.deviceTokenRepository = deviceTokenRepository;
    }

    @Override
    public void sendPush(Long userId, NotificationEvent event) {
        List<UserDeviceToken> devices = deviceTokenRepository.findAllByUserIdAndActiveTrue(userId);
        log.debug("Push notification queued for user {} ({} active device(s)): [{}] {}",
                userId, devices.size(), event.type(), event.title());
    }
}
