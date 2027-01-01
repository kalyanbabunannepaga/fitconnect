package com.fitconnect.web;

import com.fitconnect.live.Presence;
import com.fitconnect.support.Message;
import com.fitconnect.support.SupportService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/** The front desk's side of the chats, for the ADMIN role only (see SecurityConfig). */
@RestController
@RequestMapping("/api/admin/chat")
public class AdminSupportController {

    /** An answer to a member, with who they are as the admin's device knows them. */
    public record Reply(@NotBlank @Size(max = 60) String name, @NotBlank @Email @Size(max = 120) String email,
                        @NotBlank @Size(max = 1000) String body) {
    }

    private final SupportService support;
    private final Presence presence;

    public AdminSupportController(SupportService support, Presence presence) {
        this.support = support;
        this.presence = presence;
    }

    /** Messages from members that the desk's device does not have yet. */
    @GetMapping
    public List<Message> waiting() {
        return support.waitingForDesk();
    }

    /** The desk's device has saved these, so the server forgets them. */
    @PostMapping("/received")
    public void received(@Valid @RequestBody MessageController.Received body) {
        support.receivedByDesk(body.ids());
    }

    /** Answers a member. */
    @PostMapping("/{userId}")
    public Message reply(@PathVariable long userId, @Valid @RequestBody Reply reply) {
        return support.fromAdmin(userId, reply.name(), reply.email(), reply.body());
    }

    /** Which members are there, by email address. */
    @GetMapping("/presence")
    public Map<String, Presence.Status> presence() {
        return presence.members();
    }
}
