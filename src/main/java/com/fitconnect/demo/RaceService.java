package com.fitconnect.demo;

import com.fitconnect.booking.BookingService;
import com.fitconnect.common.ApiException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.Semaphore;

/** Lets 200 people compete for 20 seats, using the real booking code. Its data is removed afterwards. */
@Service
public class RaceService {

    static final int SEATS = 20;
    static final int PEOPLE = 200;

    /** How the race ended. Confirmed and seatsTaken must both equal seats, or a seat was sold twice. */
    public record Result(int people, int seats, int confirmed, int rejectedFull, int seatsTaken, long millis) {
    }

    private final Semaphore oneAtATime = new Semaphore(1);
    private final BookingService bookings;
    private final JdbcClient db;

    public RaceService(BookingService bookings, JdbcClient db) {
        this.bookings = bookings;
        this.db = db;
    }

    /**
     * Runs one race.
     *
     * @throws ApiException if another race is running, because two would only slow each other down
     */
    public Result race() throws InterruptedException, ExecutionException {
        if (!oneAtATime.tryAcquire()) {
            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS,
                    "A demo is already running, try again in a few seconds");
        }
        try {
            long sessionId = db.sql("""
                            insert into class_session (title, trainer, starts_at, capacity, demo)
                            values ('Race demo', 'demo', now(), ?, true) returning id""")
                    .param(SEATS).query(Long.class).single();
            try {
                return run(sessionId);
            } finally {
                db.sql("delete from class_session where id = ? and demo").param(sessionId).update();
            }
        } finally {
            oneAtATime.release();
        }
    }

    private Result run(long sessionId) throws InterruptedException, ExecutionException {
        CountDownLatch start = new CountDownLatch(1);
        List<Future<Boolean>> results = new ArrayList<>();
        long begin;
        try (ExecutorService pool = Executors.newVirtualThreadPerTaskExecutor()) {
            for (int i = 0; i < PEOPLE; i++) {
                String email = "person" + i + "@demo.test";
                results.add(pool.submit(() -> {
                    start.await();
                    return getsASeat(sessionId, email);
                }));
            }
            begin = System.nanoTime();
            start.countDown();
        }
        long millis = (System.nanoTime() - begin) / 1_000_000;
        int confirmed = 0;
        for (Future<Boolean> result : results) {
            if (result.get()) {
                confirmed++;
            }
        }
        int taken = db.sql("select booked from class_session where id = ?").param(sessionId)
                .query(Integer.class).single();
        return new Result(PEOPLE, SEATS, confirmed, PEOPLE - confirmed, taken, millis);
    }

    private boolean getsASeat(long sessionId, String email) {
        try {
            bookings.hold("demo-" + UUID.randomUUID(), sessionId, email);
            return true;
        } catch (ApiException e) {
            return false;
        }
    }
}
