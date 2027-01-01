package com.fitconnect.profile;

import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.util.UUID;

/**
 * Checks an email and password. An unknown email, a wrong password and a locked account all get the same
 * answer in the same time, so nobody can use the login page to find out who is a member.
 */
@Service
public class PasswordLoginService {

    static final String REFUSED = "Wrong email or password. After %d wrong tries an account is locked for %d minutes."
            .formatted(LoginAttempts.MAX_FAILURES, LoginAttempts.LOCK_MINUTES);

    record Credentials(long id, String passwordHash, boolean locked) {
    }

    private final JdbcClient db;
    private final PasswordEncoder passwords;
    private final AccountService accounts;
    private final LoginAttempts attempts;
    /** Compared against when the real hash must not be used, so every refusal takes the same time. */
    private final String decoyHash;

    public PasswordLoginService(JdbcClient db, PasswordEncoder passwords, AccountService accounts,
                                LoginAttempts attempts) {
        this.db = db;
        this.passwords = passwords;
        this.accounts = accounts;
        this.attempts = attempts;
        this.decoyHash = passwords.encode(UUID.randomUUID().toString());
    }

    /**
     * Logs in with the password alone, and forgets earlier wrong tries.
     *
     * @return the account that owns this email and password
     * @throws ApiException with one fixed message for every kind of refusal
     */
    public AccountService.Account login(String email, String password) {
        AccountService.Account account = check(email, password);
        attempts.succeeded(account.id());
        return account;
    }

    /**
     * Checks the password, for a login that is not complete yet.
     * Not transactional on purpose: a failed attempt must stay counted.
     *
     * @return the account that owns this email and password
     * @throws ApiException with one fixed message for every kind of refusal
     */
    public AccountService.Account check(String email, String password) {
        Credentials found = db.sql("""
                        select id, password_hash, coalesce(locked_until > now(), false) as locked
                        from app_user where email = ?""")
                .param(AccountService.normalise(email)).query(Credentials.class).optional().orElse(null);
        if (found == null || found.locked()) {
            passwords.matches(password, decoyHash);
            throw refused();
        }
        if (!passwords.matches(password, found.passwordHash())) {
            attempts.failed(found.id());
            throw refused();
        }
        return accounts.get(found.id());
    }

    private static ApiException refused() {
        return new ApiException(HttpStatus.UNAUTHORIZED, REFUSED);
    }
}
