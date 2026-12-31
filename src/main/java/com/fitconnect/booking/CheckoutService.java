package com.fitconnect.booking;

import com.fitconnect.common.ApiException;
import com.fitconnect.membership.MembershipService;
import com.fitconnect.payment.PaymentGateway;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.util.UUID;

/**
 * Talks to the payment provider. Kept apart from BookingService so that
 * no database transaction stays open while waiting for another company's server.
 */
@Service
public class CheckoutService {

    private static final Logger log = LoggerFactory.getLogger(CheckoutService.class);

    private final BookingService bookings;
    private final PaymentGateway gateway;
    private final MembershipService memberships;

    public CheckoutService(BookingService bookings, PaymentGateway gateway, MembershipService memberships) {
        this.bookings = bookings;
        this.gateway = gateway;
        this.memberships = memberships;
    }

    /**
     * Holds a seat and opens an order with the payment provider. Safe to repeat with the same key.
     *
     * @throws ApiException if the person has no membership or the seat cannot be held
     */
    public Booking start(String idempotencyKey, long sessionId, String email) {
        memberships.requireActive(email);
        bookings.requireUpcoming(sessionId);
        Booking held = bookings.hold(idempotencyKey, sessionId, email);
        if (!held.status().equals("PENDING") || held.orderId() != null) {
            return held;
        }
        String orderId = bookings.attachOrder(held.id(),
                gateway.createOrder(held.amountPaise(), held.id().toString()));
        return new Booking(held.id(), held.sessionId(), held.status(), held.amountPaise(), orderId);
    }

    /**
     * Moves a booking to another slot. No money changes hands, because the class is the same.
     *
     * @throws ApiException if the membership has ended or the move is not allowed
     */
    public Booking reschedule(UUID bookingId, String email, long sessionId) {
        memberships.requireActive(email);
        return bookings.reschedule(bookingId, email, sessionId);
    }

    /**
     * Confirms a booking after payment.
     *
     * @throws ApiException if the signature does not match this booking's order
     */
    public Booking confirm(UUID bookingId, String email, String paymentId, String signature) {
        Booking booking = bookings.find(bookingId, email);
        // The signature proves the payment provider approved this order. The browser is never trusted.
        if (booking.orderId() == null || !gateway.verify(booking.orderId(), paymentId, signature)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Payment could not be verified");
        }
        return bookings.confirm(bookingId, email, paymentId);
    }

    /** Cancels a booking and refunds it. A failed refund is kept as REFUND_PENDING; the booking stays cancelled. */
    public void cancel(UUID bookingId, String email) {
        BookingService.Cancelled cancelled = bookings.cancel(bookingId, email);
        if (cancelled.paymentIdToRefund() == null) {
            return;
        }
        try {
            gateway.refund(cancelled.paymentIdToRefund(), cancelled.amountPaise());
            bookings.markRefunded(bookingId);
        } catch (RuntimeException e) {
            log.warn("Refund failed for booking {}, left as REFUND_PENDING", bookingId, e);
        }
    }
}
