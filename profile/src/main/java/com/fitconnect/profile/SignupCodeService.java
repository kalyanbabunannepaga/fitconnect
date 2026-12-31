package com.fitconnect.profile;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;

/**
 * Proves that a new member owns the email address before the account is created.
 * A code lasts 10 minutes, works once, allows 5 tries, and a new one can be sent only after a minute.
 */
@Service
public class SignupCodeService {

    static final int MAX_ATTEMPTS = 5;

    private final JdbcClient db;
    private final OneTimeCodes codes;
    private final MessageSender sender;

    public SignupCodeService(JdbcClient db, OneTimeCodes codes, MessageSender sender) {
        this.db = db;
        this.codes = codes;
        this.sender = sender;
    }

    /** False when email is not set up, so sign-up cannot ask for a code. */
    public boolean required() {
        return sender.ready();
    }

    /** Emails a code. The reply is the same whether or not the address has an account; only the email differs. */
    public void request(String email) {
        if (!required()) {
            throw OneTimeCodes.unavailable();
        }
        forgetAbandoned();
        String to = AccountService.normalise(email);
        String code = codes.create();
        int saved = db.sql("""
                        insert into signup_code (email, code_hash, expires_at)
                        values (?, ?, now() + interval '10 minutes')
                        on conflict (email) do update set code_hash = excluded.code_hash,
                            expires_at = excluded.expires_at, attempts = 0, sent_at = now()
                        where signup_code.sent_at < now() - interval '60 seconds'""")
                .params(to, codes.hash(code)).update();
        if (saved == 0) {
            return;
        }
        String text = hasAccount(to)
                ? "Someone tried to create a FitConnect account with this address, but you already have one. "
                        + "Log in, or use \"Forgot password?\". If it was not you, ignore this email."
                : "Your code is " + code + ". Enter it to create your account. It expires in 10 minutes.\n\n"
                        + "If you did not ask for it, you can ignore this email.";
        Thread.startVirtualThread(() -> sender.send(to, "Your FitConnect sign-up", text));
    }

    /**
     * Uses up a code.
     *
     * @throws ApiException if the code is missing, wrong, used or expired
     */
    public void verify(String email, String code) {
        String address = AccountService.normalise(email);
        // Count the try first, in one statement, so parallel guesses cannot slip past the limit.
        String hash = db.sql("""
                        update signup_code set attempts = attempts + 1
                        where email = ? and expires_at > now() and attempts < ?
                        returning code_hash""")
                .params(address, MAX_ATTEMPTS).query(String.class).optional().orElse(null);
        if (!codes.matches(code, hash)) {
            throw OneTimeCodes.wrong();
        }
        // Only the first of two simultaneous uses deletes the row.
        if (db.sql("delete from signup_code where email = ? and code_hash = ?")
                .params(address, hash).update() == 0) {
            throw OneTimeCodes.wrong();
        }
    }

    /** Addresses of people who never finished signing up are not kept. */
    private void forgetAbandoned() {
        db.sql("delete from signup_code where expires_at < now() - interval '1 day'").update();
    }

    private boolean hasAccount(String email) {
        return db.sql("select count(*) from app_user where email = ?")
                .param(email).query(Integer.class).single() > 0;
    }
}
