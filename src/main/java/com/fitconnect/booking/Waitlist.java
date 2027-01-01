package com.fitconnect.booking;

import com.fitconnect.common.ApiException;
import com.fitconnect.events.Outbox;
import com.fitconnect.membership.MembershipService;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * The queue for full classes. A freed seat goes to the person who has waited longest, as an ordinary unpaid
 * booking: it holds the seat for the usual ten minutes, and if it is not paid it passes to the next person.
 */
@Service
public class Waitlist {

    /** A place in a queue. Position 1 gets the next free seat. */
    public record Place(long sessionId, int position) {
    }

    private final JdbcClient db;
    private final SeatLedger seats;
    private final Outbox outbox;
    private final MembershipService memberships;

    Waitlist(JdbcClient db, SeatLedger seats, Outbox outbox, MembershipService memberships) {
        this.db = db;
        this.seats = seats;
        this.outbox = outbox;
        this.memberships = memberships;
    }

    /**
     * Joins the queue. The class row is locked, so a seat cannot be freed unnoticed while joining.
     *
     * @throws ApiException without a membership, if the class is not full or has started, or if already in
     */
    @Transactional
    public Place join(long sessionId, String email) {
        memberships.requireActive(email);
        boolean full = db.sql("""
                        select booked >= capacity from class_session
                        where id = ? and not cancelled and not demo and starts_at > now() for update""")
                .param(sessionId).query(Boolean.class).optional()
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "No upcoming class with this number"));
        if (!full) {
            throw new ApiException(HttpStatus.CONFLICT, "This class has a free seat. Book it instead.");
        }
        if (holdsSeat(sessionId, email)) {
            throw new ApiException(HttpStatus.CONFLICT, "You have already booked this class");
        }
        try {
            db.sql("insert into waitlist (session_id, member_email) values (?, ?)")
                    .params(sessionId, email).update();
        } catch (DuplicateKeyException e) {
            throw new ApiException(HttpStatus.CONFLICT, "You are already on the waitlist");
        }
        return places(email).stream().filter(p -> p.sessionId() == sessionId).findFirst().orElseThrow();
    }

    /** Leaves a queue. Leaving one you are not in does nothing. */
    public void leave(long sessionId, String email) {
        db.sql("delete from waitlist where session_id = ? and member_email = ?").params(sessionId, email).update();
    }

    /** The queues this member is in. */
    public List<Place> places(String email) {
        return db.sql("""
                        select w.session_id, (select count(*)::int from waitlist a
                                              where a.session_id = w.session_id and a.id <= w.id) as position
                        from waitlist w join class_session s on s.id = w.session_id
                        where w.member_email = ? and s.starts_at > now()""")
                .param(email).query(Place.class).list();
    }

    /** Gives free seats to the people waiting. Runs inside the transaction that freed or added the seats. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void fill(long sessionId) {
        while (hasFreeSeat(sessionId)) {
            Optional<String> next = db.sql("""
                            delete from waitlist where id = (select id from waitlist where session_id = ?
                                                             order by id limit 1 for update skip locked)
                            returning member_email""")
                    .param(sessionId).query(String.class).optional();
            if (next.isEmpty()) {
                return;
            }
            // Someone who can no longer book loses the place, and the seat goes to the one behind.
            if (memberships.status(next.get()).active() && !holdsSeat(sessionId, next.get())) {
                offer(sessionId, next.get());
            }
        }
    }

    /** Ends the queue of a cancelled class and tells the people in it. */
    @Transactional
    public void close(long sessionId) {
        List<String> waiting = db.sql("delete from waitlist where session_id = ? returning member_email")
                .param(sessionId).query(String.class).list();
        waiting.forEach(email -> outbox.add("WAITLIST_CLOSED", UUID.randomUUID(), email,
                "Cancelled: " + describe(sessionId) + ". You were on its waitlist."));
    }

    private void offer(long sessionId, String email) {
        seats.reserve(sessionId);
        UUID id = UUID.randomUUID();
        db.sql("insert into booking (id, session_id, member_email, status) values (?, ?, ?, 'PENDING')")
                .params(id, sessionId, email).update();
        db.sql("insert into payment (id, booking_id, amount_paise, status) values (?, ?, ?, 'CREATED')")
                .params(UUID.randomUUID(), id, BookingService.PRICE_PAISE).update();
        outbox.add("SEAT_OFFERED", id, email, "A seat opened in " + describe(sessionId) + ". Pay within "
                + HoldExpiry.HOLD_MINUTES + " minutes under My bookings to keep it.");
    }

    private boolean hasFreeSeat(long sessionId) {
        return db.sql("""
                        select booked < capacity from class_session
                        where id = ? and not cancelled and starts_at > now() for update""")
                .param(sessionId).query(Boolean.class).optional().orElse(false);
    }

    private boolean holdsSeat(long sessionId, String email) {
        return db.sql("""
                        select count(*) from booking
                        where session_id = ? and member_email = ? and status in ('PENDING', 'CONFIRMED')""")
                .params(sessionId, email).query(Integer.class).single() > 0;
    }

    private String describe(long sessionId) {
        return db.sql("""
                        select title || ' on ' || to_char(starts_at at time zone 'Asia/Kolkata', 'Dy DD Mon, HH24:MI')
                        from class_session where id = ?""")
                .param(sessionId).query(String.class).single();
    }
}
