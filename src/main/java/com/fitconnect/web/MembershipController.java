package com.fitconnect.web;

import com.fitconnect.auth.CurrentUser;
import com.fitconnect.common.RateLimiter;
import com.fitconnect.membership.MembershipService;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/** A member's own membership: trial, purchase and cancellation. */
@RestController
@RequestMapping("/api/membership")
public class MembershipController {

    private static final int PURCHASES_PER_MINUTE = 10;

    private final MembershipService memberships;
    private final RateLimiter limits;

    public MembershipController(MembershipService memberships, RateLimiter limits) {
        this.memberships = memberships;
        this.limits = limits;
    }

    /** Whether the person is a member, until when, and what it costs. */
    @GetMapping
    public MembershipService.Status status(@AuthenticationPrincipal Jwt jwt) {
        return memberships.status(CurrentUser.from(jwt).email());
    }

    /** Ends the membership now. */
    @DeleteMapping
    public MembershipService.Status cancel(@AuthenticationPrincipal Jwt jwt) {
        return memberships.cancel(CurrentUser.from(jwt).email());
    }

    /** Starts the one free trial. */
    @PostMapping("/trial")
    public MembershipService.Status startTrial(@AuthenticationPrincipal Jwt jwt) {
        return memberships.startTrial(CurrentUser.from(jwt).email());
    }

    /** Starts a purchase. The membership begins only after payment. */
    @PostMapping
    public MembershipService.Order subscribe(@AuthenticationPrincipal Jwt jwt) {
        CurrentUser user = CurrentUser.from(jwt);
        limits.check("subscribe:" + user.id(), PURCHASES_PER_MINUTE);
        return memberships.start(user.email());
    }

    /** Activates the membership with the proof from the payment window. */
    @PostMapping("/{id}/confirm")
    public MembershipService.Status confirm(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id,
                                            @Valid @RequestBody PaymentProof proof) {
        return memberships.confirm(id, CurrentUser.from(jwt).email(), proof.paymentId(), proof.signature());
    }
}
