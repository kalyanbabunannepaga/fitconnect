package com.fitconnect.assistant;

import com.fitconnect.booking.BookingService;
import com.fitconnect.membership.MembershipService;

/** The money facts every model prompt carries. Without them a model guesses, and it guesses in dollars. */
final class Prices {

    private Prices() {
    }

    static String facts() {
        return ("All money is in Indian rupees: write ₹, never dollars or another currency, and never convert. "
                + "Membership is ₹%d for %d days and lets a member book. Each class costs ₹%d more, paid when "
                + "booking. The free trial lasts %d days.")
                .formatted(MembershipService.PRICE_PAISE / 100, MembershipService.DAYS,
                        BookingService.PRICE_PAISE / 100, MembershipService.TRIAL_DAYS);
    }
}
