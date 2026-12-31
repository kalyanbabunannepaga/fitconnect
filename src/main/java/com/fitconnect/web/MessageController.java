package com.fitconnect.web;

import com.fitconnect.auth.CurrentUser;
import com.fitconnect.notify.NotificationService;
import com.fitconnect.support.SupportService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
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

    private final NotificationService notifications;
    private final SupportService support;

    public MessageController(NotificationService notifications, SupportService support) {
        this.notifications = notifications;
        this.support = support;
    }

    /** Updates about the member's bookings and membership. */
    @GetMapping("/notifications")
    public List<NotificationService.Notification> inbox(@AuthenticationPrincipal Jwt jwt) {
        return notifications.inbox(CurrentUser.from(jwt).email());
    }

    /** The member's conversation with the front desk. */
    @GetMapping("/support")
    public List<SupportService.Message> messages(@AuthenticationPrincipal Jwt jwt) {
        return support.messages(CurrentUser.from(jwt).id());
    }

    /** Writes to the front desk. */
    @PostMapping("/support")
    public void send(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody SupportRequest request) {
        support.fromMember(CurrentUser.from(jwt), request.body());
    }
}
