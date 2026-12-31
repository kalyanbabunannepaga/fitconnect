package com.fitconnect.profile;

import org.springframework.stereotype.Service;

/** Starts, renews and ends logins. A blocked account never gets a token from any of the ways to log in. */
@Service
public class SessionService {

    /** What the browser page receives. */
    public record Session(String token, String name, String email, String role) {
    }

    /** A session and the refresh token that belongs in the cookie, never in the page. */
    public record Opened(Session session, String refreshToken) {
    }

    private final AccountService accounts;
    private final TokenService tokens;

    public SessionService(AccountService accounts, TokenService tokens) {
        this.accounts = accounts;
        this.tokens = tokens;
    }

    /**
     * Starts a login for someone who has just proved who they are.
     *
     * @throws ApiException if the account is blocked
     */
    public Opened open(AccountService.Account account) {
        accounts.requireAllowed(account.id());
        return with(account, tokens.newRefreshToken(account.id()));
    }

    /**
     * Swaps a refresh token for a new pair. The login still ends at its original time.
     *
     * @throws ApiException if the login has ended or the account is blocked
     */
    public Opened renew(String refreshToken) {
        TokenService.Renewed renewed = tokens.renew(refreshToken);
        accounts.requireAllowed(renewed.userId());
        return with(accounts.get(renewed.userId()), renewed.refreshToken());
    }

    /** Ends this login. */
    public void close(String refreshToken) {
        tokens.revoke(refreshToken);
    }

    private Opened with(AccountService.Account account, String refreshToken) {
        return new Opened(new Session(tokens.accessToken(account, refreshToken),
                account.name(), account.email(), account.role()), refreshToken);
    }
}
