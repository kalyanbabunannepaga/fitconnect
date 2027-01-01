package com.fitconnect.web;

import com.fitconnect.auth.CurrentUser;
import com.fitconnect.live.Presence;
import com.fitconnect.notify.NotificationService;
import com.fitconnect.support.Message;
import com.fitconnect.support.SupportService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** A member's inbox and conversation with the front desk. */
@RestController
@RequestMapping("/api")
public class MessageController {

    /** A message to the front desk. */
    public record SupportRequest(@NotBlank @Size(max = 1000) String body) {
    }

    /** The messages a device has saved. */
    public record Received(@NotNull @Size(max = 200) List<String> ids) {
    }

    private final NotificationService notifications;
    private final Presence presence;
    private final SupportService support;

    public MessageController(NotificationService notifications, SupportService support, Presence presence) {
        this.notifications = notifications;
        this.support = support;
        this.presence = presence;
    }

    /** Updates about the member's bookings and membership. */
    @GetMapping("/notifications")
    public List<NotificationService.Notification> inbox(@AuthenticationPrincipal Jwt jwt) {
        return notifications.inbox(CurrentUser.from(jwt).email());
    }

    /** Messages from the front desk that this member's device does not have yet. */
    @GetMapping("/support")
    public List<Message> waiting(@AuthenticationPrincipal Jwt jwt) {
        return support.waitingFor(CurrentUser.from(jwt).id());
    }

    /** The member's device has saved these, so the server forgets them. */
    @PostMapping("/support/received")
    public void received(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody Received body) {
        support.receivedByMember(CurrentUser.from(jwt).id(), body.ids());
    }

    /** Writes to the front desk. */
    @PostMapping("/support")
    public Message send(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody SupportRequest request) {
        return support.fromMember(CurrentUser.from(jwt), request.body());
    }

    /** Whether the front desk is there. */
    @GetMapping("/support/presence")
    public Presence.Status desk() {
        return presence.desk();
    }
}
