package com.fitconnect.common;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;

/** The gym is in India, so days and hours are always worked out there, wherever the server runs. */
public final class IndiaTime {

    /** The gym's time zone. */
    public static final ZoneId ZONE = ZoneId.of("Asia/Kolkata");

    private IndiaTime() {
    }

    /** The same moment, as a clock at the gym shows it. */
    public static ZonedDateTime at(OffsetDateTime moment) {
        return moment.atZoneSameInstant(ZONE);
    }

    /** Today's date at the gym, which can differ from the server's. */
    public static LocalDate today() {
        return LocalDate.now(ZONE);
    }
}
