package com.fitconnect.profile;

import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import java.security.SecureRandom;
import java.util.UUID;

/** Makes and checks 6-digit codes. Only the hash of a code is ever stored. */
@Component
public class OneTimeCodes {

    private static final int POSSIBLE_CODES = 1_000_000;

    private final PasswordEncoder passwords;
    private final SecureRandom random = new SecureRandom();
    /** Compared against when there is no code, so both cases take the same time. */
    private final String decoyHash;

    public OneTimeCodes(PasswordEncoder passwords) {
        this.passwords = passwords;
        this.decoyHash = passwords.encode(UUID.randomUUID().toString());
    }

    /** A new code that cannot be predicted from earlier ones. */
    public String create() {
        return "%06d".formatted(random.nextInt(POSSIBLE_CODES));
    }

    /** The form in which a code is stored. */
    public String hash(String code) {
        return passwords.encode(code);
    }

    /**
     * Compares a code with a stored hash.
     *
     * @param code what the person typed, or null
     * @param hash the stored hash, or null if no code is waiting
     */
    public boolean matches(String code, String hash) {
        boolean same = passwords.matches(code == null ? "" : code, hash == null ? decoyHash : hash);
        return same && code != null && hash != null;
    }

    /** The one answer for a wrong, used, expired or missing code. */
    static ApiException wrong() {
        return new ApiException(HttpStatus.UNAUTHORIZED, "Wrong or expired code");
    }

    /** The answer when this server cannot send email. */
    static ApiException unavailable() {
        return new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "Email codes are not set up on this server");
    }
}
