package com.fitconnect.booking;

import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Keeps a week of class slots available, built from the weekly templates. */
@Component
public class SlotGenerator {

    private final JdbcClient db;

    public SlotGenerator(JdbcClient db) {
        this.db = db;
    }

    /** Adds missing slots at start-up and every hour. Slots that exist, even cancelled ones, are left alone. */
    @EventListener(ApplicationReadyEvent.class)
    @Scheduled(cron = "0 5 * * * *")
    public void generate() {
        db.sql("""
                insert into class_session (title, trainer, starts_at, capacity)
                select t.title, t.trainer, (d::date + t.at_time) at time zone 'Asia/Kolkata', t.capacity
                from class_template t,
                     generate_series((now() at time zone 'Asia/Kolkata')::date::timestamp,
                                     (now() at time zone 'Asia/Kolkata')::date::timestamp + interval '7 days',
                                     interval '1 day') d
                on conflict do nothing""").update();
    }
}
