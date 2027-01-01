package com.fitconnect.demo;

import com.fitconnect.booking.Booking;
import com.fitconnect.booking.BookingService;
import com.fitconnect.common.ApiException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.Semaphore;
import java.util.function.Supplier;

/** Sends one throwaway booking through the real path and times every stop on the way. */
@Service
public class TraceService {

    private static final int WAIT_MILLIS = 10_000;
    private static final int LOOK_EVERY = 50;

    /** One stop. Millis counts from the start of the trace. Not done means it was not seen in time. */
    public record Step(String name, String detail, long millis, boolean done) {
    }

    private final Semaphore oneAtATime = new Semaphore(1);
    private final BookingService bookings;
    private final JdbcClient db;

    public TraceService(BookingService bookings, JdbcClient db) {
        this.bookings = bookings;
        this.db = db;
    }

    /**
     * Books a seat in a hidden class for a made-up person, follows its event, then removes all of it.
     *
     * @throws ApiException if another trace is running
     */
    public List<Step> trace() throws InterruptedException {
        if (!oneAtATime.tryAcquire()) {
            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS,
                    "A demo is already running, try again in a few seconds");
        }
        String email = "trace-" + UUID.randomUUID() + "@demo.test";
        long sessionId = db.sql("""
                        insert into class_session (title, trainer, starts_at, capacity, demo)
                        values ('Trace demo', 'demo', now(), 1, true) returning id""")
                .query(Long.class).single();
        UUID booking = null;
        try {
            long start = System.nanoTime();
            List<Step> steps = new ArrayList<>();
            String key = "trace-" + UUID.randomUUID();
            Booking held = bookings.hold(key, sessionId, email);
            booking = held.id();
            steps.add(step(start, "Seat locked", "One conditional update took the only seat", true));
            boolean same = bookings.hold(key, sessionId, email).id().equals(held.id());
            steps.add(step(start, "Same request sent again", "The key returned the first booking", same));
            bookings.confirm(held.id(), email, "trace_payment");
            steps.add(step(start, "Payment recorded",
                    "Booking, payment and event saved in one transaction (payment made up)", true));

            UUID id = held.id();
            boolean sent = await(() -> db.sql("""
                            select status from outbox_event where aggregate_id = ? and status = 'SENT'""")
                    .param(id).query(String.class).optional()).isPresent();
            steps.add(step(start, "Event sent to Kafka", "The relay read it from the outbox table", sent));
            Optional<String> source = await(() -> db.sql("select source from notification where email = ? limit 1")
                    .param(email).query(String.class).optional());
            steps.add(step(start, "Notification delivered", source.orElse("Not seen yet"), source.isPresent()));
            return steps;
        } finally {
            remove(sessionId, booking, email);
            oneAtATime.release();
        }
    }

    private void remove(long sessionId, UUID booking, String email) {
        db.sql("delete from notification where email = ?").param(email).update();
        if (booking != null) {
            db.sql("delete from outbox_event where aggregate_id = ?").param(booking).update();
        }
        db.sql("delete from class_session where id = ? and demo").param(sessionId).update();
    }

    private static Step step(long start, String name, String detail, boolean done) {
        return new Step(name, detail, (System.nanoTime() - start) / 1_000_000, done);
    }

    private static Optional<String> await(Supplier<Optional<String>> look) throws InterruptedException {
        Optional<String> found = look.get();
        for (int waited = 0; found.isEmpty() && waited < WAIT_MILLIS; waited += LOOK_EVERY) {
            Thread.sleep(LOOK_EVERY);
            found = look.get();
        }
        return found;
    }
}
