package com.fitconnect.booking;

import com.fitconnect.common.ApiException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Optional;
import java.util.UUID;

/** Remembers which booking each request key made, so a repeated request does not book twice. */
@Component
public class IdempotencyKeys {

    private final JdbcClient db;

    IdempotencyKeys(JdbcClient db) {
        this.db = db;
    }

    /**
     * Claims the key for this request. A concurrent claim of the same key waits here until the first
     * transaction commits or rolls back.
     *
     * @return empty if the key is new, otherwise the booking the first request made
     * @throws ApiException if the key was used for a different request
     */
    public Optional<UUID> claim(String key, String request) {
        String hash = sha256(request);
        int claimed = db.sql("""
                        insert into idempotency_request (idem_key, request_hash) values (?, ?)
                        on conflict (idem_key) do nothing""")
                .params(key, hash).update();
        if (claimed == 1) {
            return Optional.empty();
        }
        record Stored(String requestHash, UUID bookingId) {
        }
        Stored stored = db.sql("select request_hash, booking_id from idempotency_request where idem_key = ?")
                .param(key).query(Stored.class).single();
        if (!stored.requestHash().equals(hash)) {
            throw new ApiException(HttpStatus.UNPROCESSABLE_ENTITY,
                    "This Idempotency-Key was already used for a different request");
        }
        return Optional.of(stored.bookingId());
    }

    /** Records what the claimed request made. It must run in the same transaction as the claim. */
    public void remember(String key, UUID bookingId) {
        db.sql("update idempotency_request set booking_id = ? where idem_key = ?").params(bookingId, key).update();
    }

    private static String sha256(String value) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
