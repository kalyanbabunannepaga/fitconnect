package com.fitconnect.profile;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** Member accounts, for the ADMIN role only (see SecurityConfig). */
@RestController
@RequestMapping("/api/admin/members")
public class AdminMemberController {

    /** Whether the member should be blocked. */
    public record Block(boolean blocked) {
    }

    private final AccountService accounts;
    private final TokenService tokens;

    public AdminMemberController(AccountService accounts, TokenService tokens) {
        this.accounts = accounts;
        this.tokens = tokens;
    }

    /** Every member and whether they are blocked. */
    @GetMapping
    public List<AccountService.Member> members() {
        return accounts.members();
    }

    /** Blocks or unblocks a member. Blocking also ends their logins. */
    @PutMapping("/{id}/blocked")
    public void block(@PathVariable long id, @RequestBody Block body) {
        accounts.setBlocked(id, body.blocked());
        if (body.blocked()) {
            tokens.revokeAll(id);
        }
    }
}
