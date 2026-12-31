package com.fitconnect.booking;

import java.time.OffsetDateTime;

/** One class at one time, with how many of its seats are taken. */
public record ClassSession(long id, String title, String trainer, OffsetDateTime startsAt,
                           int capacity, int booked) {
}
