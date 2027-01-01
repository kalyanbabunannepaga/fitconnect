package com.fitconnect.booking;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

/** Ends seat holds that were never paid for. */
@Component
public class HoldExpiry {

    static final int HOLD_MINUTES = 10;

    private final JdbcClient db;
    private final SeatLedger seats;

    private final Waitlist waitlist;

    HoldExpiry(JdbcClient db, SeatLedger seats, Waitlist waitlist) {
        this.waitlist = waitlist;
        this.db = db;
        this.seats = seats;
    }

    /** Frees seats that were held but never paid for. Holds another transaction is changing wait for next time. */
    @Scheduled(fixedDelay = 30_000)
    @Transactional
    public void expireHolds() {
        record Hold(UUID id, long sessionId) {
        }
        List<Hold> stale = db.sql("""
                        select id, session_id from booking
                        where status = 'PENDING' and created_at < now() - make_interval(mins => ?)
                        order by session_id limit 100 for update skip locked""")
                .param(HOLD_MINUTES).query(Hold.class).list();
        for (Hold hold : stale) {
            db.sql("update booking set status = 'EXPIRED' where id = ?").param(hold.id()).update();
            db.sql("update payment set status = 'EXPIRED' where booking_id = ?").param(hold.id()).update();
            seats.release(hold.sessionId());
            waitlist.fill(hold.sessionId());
        }
    }
}
