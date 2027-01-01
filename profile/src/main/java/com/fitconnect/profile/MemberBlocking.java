package com.fitconnect.profile;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** What blocking a member means: no new logins, and the ones they have end. */
@Service
public class MemberBlocking {

    private final AccountService accounts;
    private final TokenService tokens;

    MemberBlocking(AccountService accounts, TokenService tokens) {
        this.accounts = accounts;
        this.tokens = tokens;
    }

    /**
     * Blocks or unblocks a member. Both changes happen together or not at all.
     *
     * @throws ApiException if there is no member with this id
     */
    @Transactional
    public void setBlocked(long id, boolean blocked) {
        accounts.setBlocked(id, blocked);
        if (blocked) {
            tokens.revokeAll(id);
        }
    }
}
