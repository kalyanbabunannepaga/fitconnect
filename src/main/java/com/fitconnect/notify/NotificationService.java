package com.fitconnect.notify;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fitconnect.live.InboxChanged;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

/** Delivers a message to a member's inbox. The event id makes a repeated delivery harmless. */
@Service
public class NotificationService {

    private static final int MAX_LENGTH = 300;

    /** One message in an inbox. The source says how it was delivered. */
    public record Notification(long id, String email, String message, String source, OffsetDateTime createdAt) {
    }

    private final JdbcClient db;
    private final ObjectMapper json;
    private final ApplicationEventPublisher events;

    public NotificationService(JdbcClient db, ObjectMapper json, ApplicationEventPublisher events) {
        this.db = db;
        this.json = json;
        this.events = events;
    }

    /**
     * Stores one event as a message. A repeated event changes nothing and tells no one.
     *
     * @throws IllegalArgumentException if the event cannot be read, so it is retried and then set aside
     */
    public void deliver(String payload, String source) {
        JsonNode event;
        try {
            event = json.readTree(payload);
        } catch (JsonProcessingException e) {
            throw new IllegalArgumentException("Unreadable event", e);
        }
        String message = event.required("message").asText();
        String email = event.required("email").asText();
        int stored = db.sql("""
                        insert into notification (event_id, email, message, source) values (?, ?, ?, ?)
                        on conflict (event_id) do nothing""")
                .params(UUID.fromString(event.required("eventId").asText()), email,
                        message.substring(0, Math.min(message.length(), MAX_LENGTH)), source)
                .update();
        if (stored == 1) {
            events.publishEvent(new InboxChanged(email));
        }
    }

    /** A member's latest messages, newest first. */
    public List<Notification> inbox(String email) {
        return db.sql("""
                        select id, email, message, source, created_at from notification
                        where email = ? order by id desc limit 20""")
                .param(email).query(Notification.class).list();
    }

    /** The latest messages to anyone. For the admin only. */
    public List<Notification> recent() {
        return db.sql("select id, email, message, source, created_at from notification order by id desc limit 30")
                .query(Notification.class).list();
    }
}
