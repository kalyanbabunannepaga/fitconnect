package com.fitconnect.profile;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;

import java.util.Optional;

/**
 * Makes every account prove its email address once, also those created before codes were switched on.
 * The password and the code are needed together: with the code alone, a stranger who signed up with someone
 * else's address would keep a working password after the real owner confirmed it.
 */
@Service
public class EmailConfirmationService {

    private final JdbcClient db;
    private final PasswordLoginService passwords;
    private final LoginCodeService codes;
    private final AccountService accounts;
    private final LoginAttempts attempts;

    public EmailConfirmationService(JdbcClient db, PasswordLoginService passwords, LoginCodeService codes,
                                    AccountService accounts, LoginAttempts attempts) {
        this.db = db;
        this.passwords = passwords;
        this.codes = codes;
        this.accounts = accounts;
        this.attempts = attempts;
    }

    /**
     * Checks the password, and the emailed code if the address was never confirmed. Without a code it sends one.
     * Where the server cannot send email, the password is enough.
     *
     * @param code the code from the email, or null when the person has not been asked for one
     * @return the account, or empty if a code has just been sent and is needed to finish
     * @throws ApiException for a wrong password or code, or a blocked account
     */
    public Optional<AccountService.Account> login(String email, String password, String code) {
        AccountService.Account account = passwords.check(email, password);
        accounts.requireAllowed(account.id());
        if (!codes.available() || confirmed(account.id())) {
            attempts.succeeded(account.id());
            return Optional.of(account);
        }
        if (code == null) {
            codes.request(account.email());
            return Optional.empty();
        }
        codes.verify(account.email(), code);
        confirm(account.id());
        return Optional.of(account);
    }

    /** Remembers that the owner has proved the address and chosen the password, so no code is asked again. */
    public void confirm(long id) {
        db.sql("update app_user set confirmed = true where id = ?").param(id).update();
    }

    private boolean confirmed(long id) {
        return db.sql("select confirmed from app_user where id = ?").param(id).query(Boolean.class).single();
    }
}
