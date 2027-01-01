package com.fitconnect.insights;

/** What the numbers of one class suggest. The rules are plain thresholds, so the admin can check them. */
public enum Advice {
    ADD_SLOT, QUIET, FINE;

    private static final double BUSY = 0.8;
    private static final double EMPTY = 0.2;

    /**
     * Anyone waiting, or nearly full on average, means demand is higher than supply.
     *
     * @param filled  share of seats booked, from 0 to 1
     * @param waiting people on waitlists for the upcoming ones
     */
    public static Advice of(double filled, int waiting) {
        if (waiting > 0 || filled >= BUSY) {
            return ADD_SLOT;
        }
        return filled <= EMPTY ? QUIET : FINE;
    }
}
