package com.fitconnect.booking;

/** The states a booking can be in, and what they mean together. Stored and sent as the name. */
public enum BookingStatus {
    PENDING, CONFIRMED, CANCELLED, EXPIRED;

    /** Whether the stored text is this state. Text that is no state at all matches none. */
    public boolean is(String stored) {
        return name().equals(stored);
    }

    /** Whether the booking still holds a seat, so it can be cancelled and counts as the member's plan. */
    public static boolean active(String stored) {
        return PENDING.is(stored) || CONFIRMED.is(stored);
    }
}
