package com.fitconnect.profile;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/** Counts wrong passwords and wrong codes together, and locks the account after too many. */
@Component
public class LoginAttempts {

    static final int MAX_FAILURES = 5;
    static final int LOCK_MINUTES = 15;

    private final JdbcClient db;

    public LoginAttempts(JdbcClient db) {
        this.db = db;
    }

    /** Counts one wrong attempt and locks the account when the limit is reached. */
    public void failed(long accountId) {
        // One statement, so parallel guesses cannot slip past the count.
        db.sql("""
                        update app_user set
                            failed_logins = case when failed_logins + 1 >= ? then 0 else failed_logins + 1 end,
                            locked_until = case when failed_logins + 1 >= ?
                                then now() + make_interval(mins => ?) else locked_until end
                        where id = ?""")
                .params(MAX_FAILURES, MAX_FAILURES, LOCK_MINUTES, accountId).update();
    }

    /** Forgets earlier failures after a successful login. */
    public void succeeded(long accountId) {
        db.sql("update app_user set failed_logins = 0, locked_until = null where id = ?").param(accountId).update();
    }
}
