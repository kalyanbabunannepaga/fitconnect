package com.fitconnect.profile;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;

/**
 * Log in with a 6-digit code sent by email. A code lasts 5 minutes, works once,
 * allows 5 tries, and a new one can be sent only after a minute. Wrong codes
 * count towards the same account lock as wrong passwords.
 */
@Service
public class LoginCodeService {

    static final int MAX_ATTEMPTS = 5;

    record Pending(long userId, String codeHash) {
    }

    private final JdbcClient db;
    private final OneTimeCodes codes;
    private final MessageSender sender;
    private final AccountService accounts;
    private final LoginAttempts attempts;

    public LoginCodeService(JdbcClient db, OneTimeCodes codes, MessageSender sender, AccountService accounts,
                            LoginAttempts attempts) {
        this.db = db;
        this.codes = codes;
        this.sender = sender;
        this.accounts = accounts;
        this.attempts = attempts;
    }

    /** Whether this server can send codes at all. */
    public boolean available() {
        return sender.ready();
    }

    /** Emails a code. Says nothing about whether the account exists. */
    public void request(String email) {
        requireSender();
        String code = codes.create();
        // One statement: saves only for a real, unlocked account with no code sent in the last minute.
        db.sql("""
                        with who as (
                            select id, email from app_user
                            where email = ? and coalesce(locked_until <= now(), true)),
                        saved as (
                            insert into login_code (user_id, code_hash, expires_at)
                            select id, ?, now() + interval '5 minutes' from who
                            on conflict (user_id) do update set code_hash = excluded.code_hash,
                                expires_at = excluded.expires_at, attempts = 0, sent_at = now()
                            where login_code.sent_at < now() - interval '60 seconds'
                            returning user_id)
                        select who.email from who join saved on saved.user_id = who.id""")
                .params(AccountService.normalise(email), codes.hash(code))
                .query(String.class).optional()
                // Sent in the background, so the reply is as fast for unknown addresses.
                .ifPresent(to -> Thread.startVirtualThread(() -> sender.send(to, "Your FitConnect code",
                        "Your code is " + code + ". Use it to log in or set a new password. "
                                + "It works once and expires in 5 minutes.\n\n"
                                + "If you did not ask for it, you can ignore this email.")));
    }

    /**
     * Uses up a code.
     *
     * @return the account the code was sent to
     * @throws ApiException if the code is wrong, used or expired
     */
    public AccountService.Account verify(String email, String code) {
        requireSender();
        // Count the try first, in one statement, so parallel guesses cannot slip past the limit.
        Pending pending = db.sql("""
                        update login_code c set attempts = c.attempts + 1
                        from app_user u
                        where u.id = c.user_id and u.email = ? and c.expires_at > now() and c.attempts < ?
                          and coalesce(u.locked_until <= now(), true)
                        returning c.user_id, c.code_hash""")
                .params(AccountService.normalise(email), MAX_ATTEMPTS)
                .query(Pending.class).optional().orElse(null);
        boolean right = codes.matches(code, pending == null ? null : pending.codeHash());
        if (pending == null) {
            throw OneTimeCodes.wrong();
        }
        if (!right) {
            attempts.failed(pending.userId());
            throw OneTimeCodes.wrong();
        }
        // Only the first of two simultaneous uses deletes the row.
        if (db.sql("delete from login_code where user_id = ? and code_hash = ?")
                .params(pending.userId(), pending.codeHash()).update() == 0) {
            throw OneTimeCodes.wrong();
        }
        attempts.succeeded(pending.userId());
        return accounts.get(pending.userId());
    }

    private void requireSender() {
        if (!sender.ready()) {
            throw OneTimeCodes.unavailable();
        }
    }
}
