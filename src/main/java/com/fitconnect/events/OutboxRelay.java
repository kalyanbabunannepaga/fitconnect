package com.fitconnect.events;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

/**
 * Delivers saved events. Delivery is at-least-once, so consumers must tolerate duplicates.
 * Failed events are retried with growing delays and marked DEAD after the last attempt.
 */
@Component
public class OutboxRelay {

    private static final int MAX_ERROR_LENGTH = 500;

    record Event(long id, String eventType, UUID aggregateId, String payload, int attempts) {
    }

    private final JdbcClient db;
    private final EventPublisher publisher;
    private final int maxAttempts;

    public OutboxRelay(JdbcClient db, EventPublisher publisher,
                       @Value("${app.outbox.max-attempts}") int maxAttempts) {
        this.db = db;
        this.publisher = publisher;
        this.maxAttempts = maxAttempts;
    }

    /** Sends what is due. One failing event is put back for later and does not hold up the others. */
    @Scheduled(fixedDelayString = "${app.outbox.poll-ms}")
    @Transactional
    public void relay() {
        // "skip locked" lets several app instances share the work without sending the same row together.
        List<Event> due = db.sql("""
                        select id, event_type, aggregate_id, payload, attempts from outbox_event
                        where status = 'PENDING' and next_attempt_at <= now()
                        order by id limit 50 for update skip locked""")
                .query(Event.class).list();
        for (Event event : due) {
            try {
                publisher.publish(event.eventType(), event.aggregateId().toString(), event.payload());
                db.sql("update outbox_event set status = 'SENT' where id = ?").param(event.id()).update();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return;
            } catch (Exception e) {
                retryLater(event, e);
            }
        }
    }

    private void retryLater(Event event, Exception failure) {
        int attempts = event.attempts() + 1;
        String error = String.valueOf(failure.getMessage());
        db.sql("""
                        update outbox_event set attempts = ?, status = ?, last_error = ?,
                        next_attempt_at = now() + make_interval(secs => ?) where id = ?""")
                .params(attempts, attempts >= maxAttempts ? "DEAD" : "PENDING",
                        error.substring(0, Math.min(error.length(), MAX_ERROR_LENGTH)),
                        Math.pow(2, attempts), event.id())
                .update();
    }
}
