package com.fitconnect.web;

import com.fitconnect.membership.MembershipService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Locale;

/** Memberships as the admin sees them, for the ADMIN role only (see SecurityConfig). */
@RestController
@RequestMapping("/api/admin/memberships")
public class AdminMembershipController {

    /** Who gets free days. */
    public record Grant(@NotBlank @Email @Size(max = 120) String email) {
    }

    private final MembershipService memberships;

    public AdminMembershipController(MembershipService memberships) {
        this.memberships = memberships;
    }

    /** Everyone with a running membership. */
    @GetMapping
    public List<MembershipService.Active> active() {
        return memberships.active();
    }

    /** Gives a member free days. */
    @PostMapping
    public void grant(@Valid @RequestBody Grant body) {
        memberships.grant(body.email().trim().toLowerCase(Locale.ROOT));
    }
}
