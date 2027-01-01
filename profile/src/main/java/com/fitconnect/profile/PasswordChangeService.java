package com.fitconnect.profile;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

/** Changing a password while logged in: the old one is proved again, then every other login is ended. */
@Service
public class PasswordChangeService {

    private final AccountService accounts;
    private final PasswordLoginService passwords;
    private final TokenService tokens;
    private final SessionService sessions;

    public PasswordChangeService(AccountService accounts, PasswordLoginService passwords, TokenService tokens,
                                 SessionService sessions) {
        this.accounts = accounts;
        this.passwords = passwords;
        this.tokens = tokens;
        this.sessions = sessions;
    }

    /**
     * Sets a new password and starts a fresh login for the caller. Wrong tries count towards the account lock,
     * so a stolen session cannot be used to guess the password. A refusal is a 400, not a 401, because the
     * caller's login is still good and the page must not drop it.
     *
     * @throws ApiException if the current password is wrong, the account is locked, blocked or the admin's
     */
    public SessionService.Opened change(long accountId, String current, String replacement) {
        AccountService.Account account = accounts.get(accountId);
        if ("ADMIN".equals(account.role())) {
            // The admin's password comes from the server's settings and would be put back on the next start.
            throw new ApiException(HttpStatus.FORBIDDEN, "The admin password is set on the server");
        }
        accounts.requireAllowed(accountId);
        try {
            passwords.login(account.email(), current);
        } catch (ApiException e) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Your current password is wrong, or the account is "
                    + "locked after too many tries");
        }
        // Logins end first: if saving then fails, the caller logs in again instead of old logins living on.
        tokens.revokeAll(accountId);
        accounts.setPassword(accountId, replacement);
        return sessions.open(account);
    }
}
