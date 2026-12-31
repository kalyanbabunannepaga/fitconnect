package com.fitconnect.web;

import com.fitconnect.auth.CurrentUser;
import com.fitconnect.booking.BookingService;
import com.fitconnect.common.ApiException;
import com.fitconnect.membership.MembershipService;
import com.fitconnect.payment.ConditionalOnSimulation;
import com.fitconnect.payment.SimulatedGateway;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/**
 * Plays the part of the provider's payment window. With a real provider this class is not loaded, so there is
 * no address left that could approve a payment without paying.
 */
@RestController
@ConditionalOnSimulation
public class SimulatedPaymentController {

    private final SimulatedGateway simulator;
    private final BookingService bookings;
    private final MembershipService memberships;

    public SimulatedPaymentController(SimulatedGateway simulator, BookingService bookings,
                                      MembershipService memberships) {
        this.simulator = simulator;
        this.bookings = bookings;
        this.memberships = memberships;
    }

    /** Approves the payment for one of the member's own bookings. */
    @PostMapping("/api/bookings/{id}/simulate-payment")
    public SimulatedGateway.Approval payBooking(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        return approve(bookings.find(id, CurrentUser.from(jwt).email()).orderId());
    }

    /** Approves the payment for the member's own membership purchase. */
    @PostMapping("/api/membership/{id}/simulate-payment")
    public SimulatedGateway.Approval payMembership(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        return approve(memberships.find(id, CurrentUser.from(jwt).email()).orderId());
    }

    private SimulatedGateway.Approval approve(String orderId) {
        if (orderId == null) {
            throw new ApiException(HttpStatus.NOT_FOUND, "Not available");
        }
        return simulator.approve(orderId);
    }
}
