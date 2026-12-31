package com.fitconnect.events;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Events are saved in the same transaction as the change, so neither can exist without the other. */
@Repository
public class Outbox {

    /** How many events are in one state: PENDING, SENT or DEAD. */
    public record StatusCount(String status, int total) {
    }

    private final JdbcClient db;
    private final ObjectMapper json;

    public Outbox(JdbcClient db, ObjectMapper json) {
        this.db = db;
        this.json = json;
    }

    /**
     * Saves an event for later delivery.
     *
     * @throws org.springframework.transaction.IllegalTransactionStateException if the caller has no transaction
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void add(String type, UUID aggregateId, String email, String message) {
        try {
            String payload = json.writeValueAsString(Map.of(
                    "eventId", UUID.randomUUID().toString(), "type", type, "email", email, "message", message));
            db.sql("insert into outbox_event (event_type, aggregate_id, payload) values (?, ?, ?)")
                    .params(type, aggregateId, payload).update();
        } catch (JsonProcessingException e) {
            throw new IllegalStateException(e);
        }
    }

    /** How delivery is going, for the admin page. */
    public List<StatusCount> countByStatus() {
        return db.sql("select status, count(*)::int as total from outbox_event group by status")
                .query(StatusCount.class).list();
    }
}
