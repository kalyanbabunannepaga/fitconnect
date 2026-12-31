package com.fitconnect.plan;

import java.time.ZonedDateTime;

/** When a member can come. Morning ends at noon. */
public enum TimeOfDay {
    ANY, MORNING, EVENING;

    private static final int NOON = 12;

    /** Whether a class at this local time suits. */
    public boolean fits(ZonedDateTime start) {
        return this == ANY || (this == MORNING) == (start.getHour() < NOON);
    }
}
