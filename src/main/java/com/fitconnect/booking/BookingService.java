package com.fitconnect.booking;

import com.fitconnect.common.ApiException;
import com.fitconnect.events.Outbox;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * Database rules for bookings. Every public write is one transaction (ACID):
 * seat count, booking, payment record and event change together or not at all.
 */
@Service
public class BookingService {

    /** What one class costs, in paise. */
    public static final int PRICE_PAISE = 29900;
    static final int HOLD_MINUTES = 10;

    /** What is still needed after a cancellation: a refund, if money was taken. */
    public record Cancelled(UUID bookingId, long sessionId, String paymentIdToRefund, int amountPaise) {
    }

    private final JdbcClient db;
    private final Outbox outbox;

    public BookingService(JdbcClient db, Outbox outbox) {
        this.db = db;
        this.outbox = outbox;
    }

    /** Upcoming classes that can be booked, for the next 8 days, full ones included. */
    public List<ClassSession> sessions() {
        return db.sql("""
                        select id, title, trainer, starts_at, capacity, booked from class_session
                        where not demo and not cancelled and starts_at > now() and starts_at < now() + interval '8 days'
                        order by starts_at""")
                .query(ClassSession.class).list();
    }

    /** A member's latest bookings in every state, newest first. */
    public List<BookingView> mine(String email) {
        return db.sql("""
                        select b.id, b.session_id, b.status, s.title, s.trainer, s.starts_at, p.amount_paise, p.order_id
                        from booking b
                        join class_session s on s.id = b.session_id
                        join payment p on p.booking_id = b.id
                        where b.member_email = ? order by b.created_at desc limit 30""")
                .param(email).query(BookingView.class).list();
    }

    /**
     * Holds a seat until payment. Sending the same idempotency key again returns the first booking.
     *
     * @throws ApiException if the class is full or already booked, or the key was used for another request
     */
    @Transactional
    public Booking hold(String idempotencyKey, long sessionId, String email) {
        String member = email.trim().toLowerCase(Locale.ROOT);
        String hash = sha256(sessionId + "|" + member);

        // A concurrent request with the same key waits here until the first one commits or rolls back.
        int claimed = db.sql("""
                        insert into idempotency_request (idem_key, request_hash) values (?, ?)
                        on conflict (idem_key) do nothing""")
                .params(idempotencyKey, hash).update();
        if (claimed == 0) {
            return replay(idempotencyKey, hash);
        }

        reserveSeat(sessionId);
        UUID id = UUID.randomUUID();
        try {
            db.sql("insert into booking (id, session_id, member_email, status) values (?, ?, ?, 'PENDING')")
                    .params(id, sessionId, member).update();
        } catch (DuplicateKeyException e) {
            throw new ApiException(HttpStatus.CONFLICT, "You have already booked this class");
        }
        db.sql("insert into payment (id, booking_id, amount_paise, status) values (?, ?, ?, 'CREATED')")
                .params(UUID.randomUUID(), id, PRICE_PAISE).update();
        db.sql("update idempotency_request set booking_id = ? where idem_key = ?")
                .params(id, idempotencyKey).update();
        return new Booking(id, sessionId, "PENDING", PRICE_PAISE, null);
    }

    /** Stores the gateway order once. A second caller gets the order that was stored first. */
    @Transactional
    public String attachOrder(UUID bookingId, String orderId) {
        db.sql("update payment set order_id = ? where booking_id = ? and order_id is null")
                .params(orderId, bookingId).update();
        return db.sql("select order_id from payment where booking_id = ?")
                .param(bookingId).query(String.class).single();
    }

    /**
     * One of the member's own bookings.
     *
     * @throws ApiException if it does not exist or belongs to someone else; the answer is the same for both
     */
    public Booking find(UUID bookingId, String email) {
        return db.sql("""
                        select b.id, b.session_id, b.status, p.amount_paise, p.order_id
                        from booking b join payment p on p.booking_id = b.id
                        where b.id = ? and b.member_email = ?""")
                .params(bookingId, email).query(Booking.class).optional()
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Booking not found"));
    }

    /**
     * Marks a verified payment. Calling it twice has the same result as calling it once.
     *
     * @throws ApiException if the hold has already ended
     */
    @Transactional
    public Booking confirm(UUID bookingId, String email, String paymentId) {
        lock(bookingId, email);
        Booking booking = find(bookingId, email);
        if (booking.status().equals("CONFIRMED")) {
            return booking;
        }
        if (!booking.status().equals("PENDING")) {
            throw new ApiException(HttpStatus.CONFLICT,
                    "This seat hold has ended. If money was taken, contact the admin for a refund.");
        }
        db.sql("update booking set status = 'CONFIRMED' where id = ?").param(bookingId).update();
        db.sql("update payment set status = 'PAID', gateway_payment_id = ? where booking_id = ?")
                .params(paymentId, bookingId).update();
        outbox.add("BOOKING_CONFIRMED", bookingId, email,
                "Booking confirmed: " + describe(booking.sessionId()));
        return find(bookingId, email);
    }

    /**
     * Moves a paid booking. The old seat is freed only if the new one could be taken.
     *
     * @throws ApiException if the new slot is full, has started or is another kind of class
     */
    @Transactional
    public Booking reschedule(UUID bookingId, String email, long newSessionId) {
        lock(bookingId, email);
        Booking booking = find(bookingId, email);
        if (!booking.status().equals("CONFIRMED")) {
            throw new ApiException(HttpStatus.CONFLICT, "Only a confirmed booking can be moved");
        }
        long oldSessionId = booking.sessionId();
        if (oldSessionId == newSessionId) {
            return booking;
        }
        requireUpcoming(oldSessionId);
        requireUpcoming(newSessionId);
        int sameClass = db.sql("""
                        select count(*) from class_session a join class_session b on a.title = b.title
                        where a.id = ? and b.id = ?""")
                .params(oldSessionId, newSessionId).query(Integer.class).single();
        if (sameClass == 0) {
            throw new ApiException(HttpStatus.CONFLICT, "You can only move to another slot of the same class");
        }
        // Always lock slot rows in id order, so two opposite moves cannot deadlock.
        if (oldSessionId < newSessionId) {
            releaseSeat(oldSessionId);
            reserveSeat(newSessionId);
        } else {
            reserveSeat(newSessionId);
            releaseSeat(oldSessionId);
        }
        try {
            db.sql("update booking set session_id = ? where id = ?").params(newSessionId, bookingId).update();
        } catch (DuplicateKeyException e) {
            throw new ApiException(HttpStatus.CONFLICT, "You have already booked that slot");
        }
        outbox.add("BOOKING_RESCHEDULED", bookingId, email, "Moved to " + describe(newSessionId));
        return find(bookingId, email);
    }

    /**
     * Cancels a booking and frees the seat. The caller must send back the money, if the result says so.
     *
     * @throws ApiException if it is not active any more or the class has started
     */
    @Transactional
    public Cancelled cancel(UUID bookingId, String email) {
        lock(bookingId, email);
        Booking booking = find(bookingId, email);
        if (!booking.status().equals("CONFIRMED") && !booking.status().equals("PENDING")) {
            throw new ApiException(HttpStatus.NOT_FOUND, "No active booking with this id");
        }
        requireUpcoming(booking.sessionId());
        db.sql("update booking set status = 'CANCELLED' where id = ?").param(bookingId).update();
        releaseSeat(booking.sessionId());
        String paymentId = db.sql("select gateway_payment_id from payment where booking_id = ? and status = 'PAID'")
                .param(bookingId).query(String.class).optional().orElse(null);
        db.sql("update payment set status = ? where booking_id = ?")
                .params(paymentId == null ? "EXPIRED" : "REFUND_PENDING", bookingId).update();
        outbox.add("BOOKING_CANCELLED", bookingId, email, "Cancelled: " + describe(booking.sessionId()));
        return new Cancelled(bookingId, booking.sessionId(), paymentId, booking.amountPaise());
    }

    /** Records that the payment provider has accepted the refund. */
    public void markRefunded(UUID bookingId) {
        db.sql("update payment set status = 'REFUNDED' where booking_id = ?").param(bookingId).update();
    }

    /** Frees seats that were held but never paid for. */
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
            releaseSeat(hold.sessionId());
        }
    }

    /**
     * Checks that a class can still be booked or left.
     *
     * @throws ApiException if it does not exist or has started
     */
    public void requireUpcoming(long sessionId) {
        boolean upcoming = db.sql("select starts_at > now() from class_session where id = ?")
                .param(sessionId).query(Boolean.class).optional()
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Class not found"));
        if (!upcoming) {
            throw new ApiException(HttpStatus.CONFLICT, "This class has already started");
        }
    }

    private void lock(UUID bookingId, String email) {
        db.sql("select id from booking where id = ? and member_email = ? for update")
                .params(bookingId, email).query(UUID.class).optional()
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Booking not found"));
    }

    // Check and increment in one statement, so two requests cannot both take the last seat.
    private void reserveSeat(long sessionId) {
        int reserved = db.sql("update class_session set booked = booked + 1 "
                        + "where id = ? and booked < capacity and not cancelled")
                .param(sessionId).update();
        if (reserved == 0) {
            boolean exists = db.sql("select count(*) from class_session where id = ?")
                    .param(sessionId).query(Integer.class).single() > 0;
            throw exists
                    ? new ApiException(HttpStatus.CONFLICT, "Class is full or was cancelled")
                    : new ApiException(HttpStatus.NOT_FOUND, "Class not found");
        }
    }

    private void releaseSeat(long sessionId) {
        db.sql("update class_session set booked = booked - 1 where id = ?").param(sessionId).update();
    }

    private String describe(long sessionId) {
        return db.sql("""
                        select title || ' on ' || to_char(starts_at at time zone 'Asia/Kolkata', 'Dy DD Mon, HH24:MI')
                        from class_session where id = ?""")
                .param(sessionId).query(String.class).single();
    }

    private Booking replay(String idempotencyKey, String hash) {
        record Stored(String requestHash, UUID bookingId) {
        }
        Stored stored = db.sql("select request_hash, booking_id from idempotency_request where idem_key = ?")
                .param(idempotencyKey).query(Stored.class).single();
        if (!stored.requestHash().equals(hash)) {
            throw new ApiException(HttpStatus.UNPROCESSABLE_ENTITY,
                    "This Idempotency-Key was already used for a different request");
        }
        return db.sql("""
                        select b.id, b.session_id, b.status, p.amount_paise, p.order_id
                        from booking b join payment p on p.booking_id = b.id where b.id = ?""")
                .param(stored.bookingId()).query(Booking.class).single();
    }

    private static String sha256(String value) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
