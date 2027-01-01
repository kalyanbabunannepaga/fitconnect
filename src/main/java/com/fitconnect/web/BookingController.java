package com.fitconnect.web;

import com.fitconnect.auth.CurrentUser;
import com.fitconnect.booking.Booking;
import com.fitconnect.booking.BookingRequests;
import com.fitconnect.booking.BookingService;
import com.fitconnect.booking.BookingView;
import com.fitconnect.booking.CheckoutService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/** A member's own bookings. The member comes from the token, so no one can name another person's booking. */
@RestController
@RequestMapping("/api/bookings")
public class BookingController {

    /** The class to book. */
    public record BookRequest(@Positive long sessionId) {
    }

    /** The class to move to. */
    public record MoveRequest(@Positive long sessionId) {
    }

    private final BookingService bookings;
    private final CheckoutService checkout;
    private final BookingRequests requests;

    public BookingController(BookingService bookings, CheckoutService checkout, BookingRequests requests) {
        this.bookings = bookings;
        this.checkout = checkout;
        this.requests = requests;
    }

    /** The member's latest bookings. */
    @GetMapping
    public List<BookingView> mine(@AuthenticationPrincipal Jwt jwt) {
        return bookings.mine(CurrentUser.from(jwt).email());
    }

    /** Holds a seat. Repeating the request with the same key returns the same booking. */
    @PostMapping
    public Booking book(@AuthenticationPrincipal Jwt jwt, @RequestHeader("Idempotency-Key") String key,
                        @Valid @RequestBody BookRequest request) {
        return requests.book(CurrentUser.from(jwt), key, request.sessionId());
    }

    /** The order to pay for an unpaid booking. */
    @PostMapping("/{id}/order")
    public Booking order(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        return checkout.order(id, CurrentUser.from(jwt).email());
    }

    /** Confirms a booking with the proof from the payment window. */
    @PostMapping("/{id}/confirm")
    public Booking confirm(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id,
                           @Valid @RequestBody PaymentProof proof) {
        return checkout.confirm(id, CurrentUser.from(jwt).email(), proof.paymentId(), proof.signature());
    }

    /** Moves a booking to another slot of the same class. */
    @PutMapping("/{id}/slot")
    public Booking move(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id,
                        @Valid @RequestBody MoveRequest request) {
        return checkout.reschedule(id, CurrentUser.from(jwt).email(), request.sessionId());
    }

    /** Cancels a booking and refunds it if it was paid. */
    @DeleteMapping("/{id}")
    public void cancel(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        checkout.cancel(id, CurrentUser.from(jwt).email());
    }
}
