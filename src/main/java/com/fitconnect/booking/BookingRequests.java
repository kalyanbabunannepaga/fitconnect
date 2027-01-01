package com.fitconnect.booking;

import com.fitconnect.auth.CurrentUser;
import com.fitconnect.common.ApiException;
import com.fitconnect.common.RateLimiter;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

/** The rules a booking request from outside must pass before a seat is held. */
@Service
public class BookingRequests {

    private static final int BOOKINGS_PER_MINUTE = 30;
    private static final int MAX_KEY_LENGTH = 64;

    private final CheckoutService checkout;
    private final RateLimiter limits;

    BookingRequests(CheckoutService checkout, RateLimiter limits) {
        this.checkout = checkout;
        this.limits = limits;
    }

    /**
     * Books a class for a member. Keys are scoped to the member, so one can never replay another's request.
     *
     * @throws ApiException if the key is empty or too long, the member asks too often, or the seat cannot be held
     */
    public Booking book(CurrentUser user, String key, long sessionId) {
        if (key.isBlank() || key.length() > MAX_KEY_LENGTH) {
            throw new ApiException(HttpStatus.BAD_REQUEST,
                    "Idempotency-Key must be 1 to " + MAX_KEY_LENGTH + " characters");
        }
        limits.check("book:" + user.id(), BOOKINGS_PER_MINUTE);
        return checkout.start(user.id() + ":" + key, sessionId, user.email());
    }
}
