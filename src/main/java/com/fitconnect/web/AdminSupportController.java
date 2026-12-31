package com.fitconnect.web;

import com.fitconnect.support.SupportService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** The front desk's side of the conversations, for the ADMIN role only (see SecurityConfig). */
@RestController
@RequestMapping("/api/admin/threads")
public class AdminSupportController {

    /** An answer to a member. */
    public record Reply(@NotBlank @Size(max = 1000) String body) {
    }

    private final SupportService support;

    public AdminSupportController(SupportService support) {
        this.support = support;
    }

    /** The latest conversations. */
    @GetMapping
    public List<SupportService.Thread> threads() {
        return support.threads();
    }

    /** One member's conversation. */
    @GetMapping("/{userId}")
    public List<SupportService.Message> thread(@PathVariable long userId) {
        return support.messages(userId);
    }

    /** Answers a member who has written before. */
    @PostMapping("/{userId}")
    public void reply(@PathVariable long userId, @Valid @RequestBody Reply reply) {
        support.fromAdmin(userId, reply.body());
    }
}
