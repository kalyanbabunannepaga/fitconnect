package com.fitconnect.booking;

import com.fitconnect.common.ApiException;
import com.fitconnect.events.Outbox;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

/**
 * Database rules for bookings. Every public write is one transaction (ACID):
 * seat count, booking, payment record and event change together or not at all.
 */
@Service
public class BookingService {

    /** What one class costs, in paise. */
    public static final int PRICE_PAISE = 29900;

    /** What is still needed after a cancellation: a refund, if money was taken. */
    public record Cancelled(UUID bookingId, long sessionId, String paymentIdToRefund, int amountPaise) {
    }

    private final JdbcClient db;
    private final Outbox outbox;
    private final SeatLedger seats;
    private final IdempotencyKeys requests;
    private final Waitlist waitlist;

    BookingService(JdbcClient db, Outbox outbox, SeatLedger seats, IdempotencyKeys requests,
                   Waitlist waitlist) {
        this.waitlist = waitlist;
        this.db = db;
        this.outbox = outbox;
        this.seats = seats;
        this.requests = requests;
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
                        select b.id, b.session_id, b.status, s.title, s.trainer, s.starts_at,
                               p.amount_paise, p.order_id,
                               case when b.status = 'PENDING' then b.created_at + make_interval(mins => ?) end as pay_by
                        from booking b
                        join class_session s on s.id = b.session_id
                        join payment p on p.booking_id = b.id
                        where b.member_email = ? order by b.created_at desc limit 30""")
                .params(HoldExpiry.HOLD_MINUTES, email).query(BookingView.class).list();
    }

    /**
     * Holds a seat until payment. Sending the same idempotency key again returns the first booking.
     *
     * @throws ApiException if the class is full or already booked, or the key was used for another request
     */
    @Transactional
    public Booking hold(String idempotencyKey, long sessionId, String email) {
        String member = email.trim().toLowerCase(Locale.ROOT);
        Optional<UUID> earlier = requests.claim(idempotencyKey, sessionId + "|" + member);
        if (earlier.isPresent()) {
            return byId(earlier.get());
        }

        seats.reserve(sessionId);
        UUID id = UUID.randomUUID();
        try {
            db.sql("insert into booking (id, session_id, member_email, status) values (?, ?, ?, 'PENDING')")
                    .params(id, sessionId, member).update();
        } catch (DuplicateKeyException e) {
            throw new ApiException(HttpStatus.CONFLICT, "You have already booked this class");
        }
        db.sql("insert into payment (id, booking_id, amount_paise, status) values (?, ?, ?, 'CREATED')")
                .params(UUID.randomUUID(), id, PRICE_PAISE).update();
        requests.remember(idempotencyKey, id);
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
        if (BookingStatus.CONFIRMED.is(booking.status())) {
            return booking;
        }
        if (!BookingStatus.PENDING.is(booking.status())) {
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
        if (!BookingStatus.CONFIRMED.is(booking.status())) {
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
            seats.release(oldSessionId);
            seats.reserve(newSessionId);
        } else {
            seats.reserve(newSessionId);
            seats.release(oldSessionId);
        }
        try {
            db.sql("update booking set session_id = ? where id = ?").params(newSessionId, bookingId).update();
        } catch (DuplicateKeyException e) {
            throw new ApiException(HttpStatus.CONFLICT, "You have already booked that slot");
        }
        waitlist.fill(oldSessionId);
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
        if (!BookingStatus.active(booking.status())) {
            throw new ApiException(HttpStatus.NOT_FOUND, "No active booking with this id");
        }
        requireUpcoming(booking.sessionId());
        db.sql("update booking set status = 'CANCELLED' where id = ?").param(bookingId).update();
        seats.release(booking.sessionId());
        String paymentId = db.sql("select gateway_payment_id from payment where booking_id = ? and status = 'PAID'")
                .param(bookingId).query(String.class).optional().orElse(null);
        // The delay leaves the first attempt, made right after this commits, to the caller.
        db.sql("update payment set status = ?, refund_after = now() + interval '1 minute' where booking_id = ?")
                .params(paymentId == null ? "EXPIRED" : "REFUND_PENDING", bookingId).update();
        outbox.add("BOOKING_CANCELLED", bookingId, email, "Cancelled: " + describe(booking.sessionId()));
        waitlist.fill(booking.sessionId());
        return new Cancelled(bookingId, booking.sessionId(), paymentId, booking.amountPaise());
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

    private String describe(long sessionId) {
        return db.sql("""
                        select title || ' on ' || to_char(starts_at at time zone 'Asia/Kolkata', 'Dy DD Mon, HH24:MI')
                        from class_session where id = ?""")
                .param(sessionId).query(String.class).single();
    }

    private Booking byId(UUID bookingId) {
        return db.sql("""
                        select b.id, b.session_id, b.status, p.amount_paise, p.order_id
                        from booking b join payment p on p.booking_id = b.id where b.id = ?""")
                .param(bookingId).query(Booking.class).single();
    }
}
