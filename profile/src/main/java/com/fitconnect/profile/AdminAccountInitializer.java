package com.fitconnect.profile;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

/** Creates the admin account from environment settings when the service starts. Nothing is hard-coded. */
@Component
public class AdminAccountInitializer implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(AdminAccountInitializer.class);
    private static final int MIN_PASSWORD_LENGTH = 8;

    record Existing(long id, String passwordHash, String role) {
    }

    private final JdbcClient db;
    private final PasswordEncoder passwords;
    private final TokenService tokens;
    private final LoginAttempts attempts;
    private final String email;
    private final String password;

    public AdminAccountInitializer(JdbcClient db, PasswordEncoder passwords, TokenService tokens,
                                   LoginAttempts attempts,
                                   @Value("${app.admin.email}") String email,
                                   @Value("${app.admin.password}") String password) {
        this.db = db;
        this.passwords = passwords;
        this.tokens = tokens;
        this.attempts = attempts;
        this.email = email;
        this.password = password;
    }

    /**
     * Makes the configured account the admin. If its role or password changes here, every login it already
     * had is ended: otherwise someone who signed up with this address earlier would become an admin too.
     * An admin from earlier settings becomes a member, so an old address and password are not a way in.
     */
    @Override
    public void run(ApplicationArguments args) {
        if (email.isBlank()) {
            return;
        }
        if (password.length() < MIN_PASSWORD_LENGTH) {
            log.warn("No admin account: ADMIN_PASSWORD needs at least {} characters", MIN_PASSWORD_LENGTH);
            return;
        }
        demoteOthers();
        Existing existing = db.sql("select id, password_hash, role from app_user where email = ?")
                .param(AccountService.normalise(email)).query(Existing.class).optional().orElse(null);
        if (existing != null && existing.role().equals("ADMIN")
                && passwords.matches(password, existing.passwordHash())) {
            attempts.succeeded(existing.id());
            confirmIfItCannotGetEmail(existing.id());
            return;
        }
        long id = db.sql("""
                        insert into app_user (name, email, password_hash, role) values ('Admin', ?, ?, 'ADMIN')
                        on conflict (email) do update set password_hash = excluded.password_hash, role = 'ADMIN',
                            blocked = false, failed_logins = 0, locked_until = null
                        returning id""")
                .params(AccountService.normalise(email), passwords.encode(password)).query(Long.class).single();
        tokens.revokeAll(id);
        confirmIfItCannotGetEmail(id);
    }

    /** The made-up default address ends in ".local". No code can reach it, so asking would lock the admin out. */
    private void confirmIfItCannotGetEmail(long id) {
        if (AccountService.normalise(email).endsWith(".local")) {
            db.sql("update app_user set confirmed = true where id = ?").param(id).update();
        }
    }

    private void demoteOthers() {
        db.sql("update app_user set role = 'MEMBER' where role = 'ADMIN' and email <> ? returning id")
                .param(AccountService.normalise(email)).query(Long.class).list()
                .forEach(tokens::revokeAll);
    }
}
