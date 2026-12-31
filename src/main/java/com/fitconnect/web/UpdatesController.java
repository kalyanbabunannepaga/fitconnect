package com.fitconnect.web;

import com.fitconnect.auth.CurrentUser;
import com.fitconnect.live.LiveUpdates;
import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

/** Live updates for open pages. */
@RestController
public class UpdatesController {

    private final LiveUpdates live;

    public UpdatesController(LiveUpdates live) {
        this.live = live;
    }

    /** A stream that says "changed" when there is something new to read. It ends when the login token does. */
    @GetMapping(path = "/api/updates", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter updates(@AuthenticationPrincipal Jwt jwt) {
        return live.open(CurrentUser.from(jwt), jwt.getExpiresAt());
    }
}
