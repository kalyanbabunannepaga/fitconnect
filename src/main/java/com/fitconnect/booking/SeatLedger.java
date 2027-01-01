package com.fitconnect.booking;

import com.fitconnect.common.ApiException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/** Counts the taken seats of each class. Callers run it inside the transaction that changes the booking. */
@Component
public class SeatLedger {

    private final JdbcClient db;

    SeatLedger(JdbcClient db) {
        this.db = db;
    }

    /**
     * Takes one seat. Check and increment are one statement, so two requests cannot both take the last one.
     *
     * @throws ApiException if the class does not exist, is full or was cancelled
     */
    public void reserve(long sessionId) {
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

    /** Gives one seat back. The caller must only do this for a booking that held one. */
    public void release(long sessionId) {
        db.sql("update class_session set booked = booked - 1 where id = ?").param(sessionId).update();
    }
}
