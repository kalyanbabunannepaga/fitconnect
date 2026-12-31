package com.fitconnect.profile;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;

/** Stores accounts: creating, reading, renaming and blocking them. Logging in is {@link PasswordLoginService}. */
@Service
public class AccountService {

    /** BCrypt reads only this many bytes, so a longer password would be cut short without anyone knowing. */
    static final int MAX_PASSWORD_BYTES = 72;

    /** What the rest of the service may know about an account. It never includes the password hash. */
    public record Account(long id, String name, String email, String role) {
    }

    /** One line in the admin's member list. */
    public record Member(long id, String name, String email, boolean blocked) {
    }

    private final JdbcClient db;
    private final PasswordEncoder passwords;

    public AccountService(JdbcClient db, PasswordEncoder passwords) {
        this.db = db;
        this.passwords = passwords;
    }

    /**
     * Creates a member account.
     *
     * @throws ApiException if the email is taken or the password is too long
     */
    public Account register(String name, String email, String password) {
        try {
            return db.sql("""
                            insert into app_user (name, email, password_hash, role) values (?, ?, ?, 'MEMBER')
                            returning id, name, email, role""")
                    .params(name.trim(), normalise(email), hash(password)).query(Account.class).single();
        } catch (DuplicateKeyException e) {
            throw new ApiException(HttpStatus.CONFLICT, "An account with this email already exists");
        }
    }

    /**
     * Finds an account by its number.
     *
     * @throws ApiException if there is none
     */
    public Account get(long id) {
        return db.sql("select id, name, email, role from app_user where id = ?")
                .param(id).query(Account.class).optional()
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Account not found"));
    }

    /** Changes the display name and returns the updated account. */
    public Account rename(long id, String name) {
        db.sql("update app_user set name = ? where id = ?").params(name.trim(), id).update();
        return get(id);
    }

    /** Replaces the password. The caller must already have proved who is asking. */
    public void setPassword(long id, String password) {
        db.sql("update app_user set password_hash = ? where id = ?").params(hash(password), id).update();
    }

    /** All members, for the admin. */
    public List<Member> members() {
        return db.sql("select id, name, email, blocked from app_user where role = 'MEMBER' order by name, id")
                .query(Member.class).list();
    }

    /**
     * Blocks or unblocks a member. The admin account cannot be blocked.
     *
     * @throws ApiException if there is no such member
     */
    public void setBlocked(long id, boolean blocked) {
        int changed = db.sql("update app_user set blocked = ? where id = ? and role = 'MEMBER'")
                .params(blocked, id).update();
        if (changed == 0) {
            throw new ApiException(HttpStatus.NOT_FOUND, "Member not found");
        }
    }

    /**
     * Checked every time a login or a renewal would hand out tokens.
     *
     * @throws ApiException if the account is blocked
     */
    public void requireAllowed(long id) {
        if (db.sql("select blocked from app_user where id = ?").param(id).query(Boolean.class).single()) {
            throw new ApiException(HttpStatus.FORBIDDEN, "This account is blocked. Please talk to the front desk.");
        }
    }

    private String hash(String password) {
        if (password.getBytes(StandardCharsets.UTF_8).length > MAX_PASSWORD_BYTES) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Choose a shorter password");
        }
        return passwords.encode(password);
    }

    /** The one form an email address is stored and looked up in. */
    static String normalise(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }
}
