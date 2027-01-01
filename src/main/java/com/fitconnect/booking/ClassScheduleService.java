package com.fitconnect.booking;

import com.fitconnect.common.ApiException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.UUID;

/** The admin's changes to the timetable. */
@Service
public class ClassScheduleService {

    private static final Logger log = LoggerFactory.getLogger(ClassScheduleService.class);

    record ActiveBooking(UUID id, String memberEmail) {
    }

    private final JdbcClient db;
    private final CheckoutService checkout;
    private final Waitlist waitlist;

    public ClassScheduleService(JdbcClient db, CheckoutService checkout, Waitlist waitlist) {
        this.waitlist = waitlist;
        this.db = db;
        this.checkout = checkout;
    }

    /**
     * Adds one class.
     *
     * @throws ApiException if the same class is already planned at that time
     */
    public void add(String title, String trainer, OffsetDateTime startsAt, int capacity) {
        try {
            db.sql("insert into class_session (title, trainer, starts_at, capacity) values (?, ?, ?, ?)")
                    .params(title.trim(), trainer.trim(), startsAt, capacity).update();
        } catch (DuplicateKeyException e) {
            throw new ApiException(HttpStatus.CONFLICT, "That class already has a slot at this time");
        }
    }

    /**
     * Changes the number of seats.
     *
     * @throws ApiException if more seats than that are already booked
     */
    @Transactional
    public void setCapacity(long sessionId, int capacity) {
        // One statement, so a booking made at the same moment cannot slip past the check.
        int changed = db.sql("""
                        update class_session set capacity = ?
                        where id = ? and booked <= ? and not cancelled and starts_at > now()""")
                .params(capacity, sessionId, capacity).update();
        if (changed == 0) {
            throw new ApiException(HttpStatus.CONFLICT, "Seats cannot go below the number already booked");
        }
        waitlist.fill(sessionId);
    }

    /**
     * Cancels a class with all its bookings and refunds them. The class is closed first, so no one can book it
     * meanwhile. A booking that cannot be cancelled does not stop the others; calling this again retries it.
     *
     * @throws ApiException if there is no such upcoming class
     */
    public void cancel(long sessionId) {
        int closed = db.sql("update class_session set cancelled = true where id = ? and starts_at > now()")
                .param(sessionId).update();
        if (closed == 0) {
            throw new ApiException(HttpStatus.NOT_FOUND, "No upcoming class with this number");
        }
        waitlist.close(sessionId);
        db.sql("select id, member_email from booking where session_id = ? and status in ('PENDING', 'CONFIRMED')")
                .param(sessionId).query(ActiveBooking.class).list()
                .forEach(this::cancelOne);
    }

    private void cancelOne(ActiveBooking booking) {
        try {
            checkout.cancel(booking.id(), booking.memberEmail());
        } catch (ApiException e) {
            // The usual reason is that the member cancelled it just now.
            log.warn("Booking {} was not cancelled with its class: {}", booking.id(), e.getMessage());
        }
    }
}
