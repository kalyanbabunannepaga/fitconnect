package com.fitconnect.web;

import com.fitconnect.auth.CurrentUser;
import com.fitconnect.booking.Waitlist;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** A member's places in the queues for full classes. */
@RestController
@RequestMapping("/api/waitlist")
public class WaitlistController {

    private final Waitlist waitlist;

    public WaitlistController(Waitlist waitlist) {
        this.waitlist = waitlist;
    }

    /** The queues the member is in. */
    @GetMapping
    public List<Waitlist.Place> mine(@AuthenticationPrincipal Jwt jwt) {
        return waitlist.places(CurrentUser.from(jwt).email());
    }

    /** Joins the queue for a class. */
    @PostMapping("/{sessionId}")
    public Waitlist.Place join(@AuthenticationPrincipal Jwt jwt, @PathVariable long sessionId) {
        return waitlist.join(sessionId, CurrentUser.from(jwt).email());
    }

    /** Leaves the queue. */
    @DeleteMapping("/{sessionId}")
    public void leave(@AuthenticationPrincipal Jwt jwt, @PathVariable long sessionId) {
        waitlist.leave(sessionId, CurrentUser.from(jwt).email());
    }
}
