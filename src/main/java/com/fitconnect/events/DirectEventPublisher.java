package com.fitconnect.events;

import com.fitconnect.notify.NotificationService;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/** Used where no Kafka broker is available, for example on free hosting. */
@Component
@Profile("!kafka")
public class DirectEventPublisher implements EventPublisher {

    private final NotificationService notifications;

    public DirectEventPublisher(NotificationService notifications) {
        this.notifications = notifications;
    }

    @Override
    public void publish(String type, String key, String payload) {
        notifications.deliver(payload, "direct (Kafka off)");
    }
}
