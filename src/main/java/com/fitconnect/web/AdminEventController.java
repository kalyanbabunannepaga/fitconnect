package com.fitconnect.web;

import com.fitconnect.events.Outbox;
import com.fitconnect.notify.NotificationService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** How message delivery is going, for the ADMIN role only (see SecurityConfig). */
@RestController
public class AdminEventController {

    /** Events by state, and the messages that arrived last. */
    public record Events(List<Outbox.StatusCount> outbox, List<NotificationService.Notification> delivered) {
    }

    private final Outbox outbox;
    private final NotificationService notifications;

    public AdminEventController(Outbox outbox, NotificationService notifications) {
        this.outbox = outbox;
        this.notifications = notifications;
    }

    /** What is waiting, sent or given up on, with the latest deliveries. */
    @GetMapping("/api/admin/events")
    public Events events() {
        return new Events(outbox.countByStatus(), notifications.recent());
    }
}
