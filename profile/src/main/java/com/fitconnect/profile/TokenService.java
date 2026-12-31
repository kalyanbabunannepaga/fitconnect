package com.fitconnect.profile;

import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.Base64;
import java.util.HexFormat;
import java.util.UUID;

/**
 * Two tokens. The access token is checked without a database.
 * The refresh token is random, stored only as a hash, and works once: each use
 * replaces it. A used one coming back later means it was copied, so the whole
 * login is ended. A login ends 15 minutes after the password or code was entered,
 * for members and the admin alike. Renewing never moves that time, and no access
 * token outlives it.
 */
@Service
public class TokenService {

    static final Duration SESSION_LIFE = Duration.ofMinutes(15);

    /** The result of a renewal: whose login it is and the token to use next time. */
    public record Renewed(long userId, String refreshToken) {
    }

    record Stored(long userId, UUID family, OffsetDateTime expiresAt) {
    }

    private final JdbcClient db;
    private final JwtEncoder jwt;
    private final SecureRandom random = new SecureRandom();

    public TokenService(JdbcClient db, JwtEncoder jwt) {
        this.db = db;
        this.jwt = jwt;
    }

    /** A signed token for the services to check. It ends when the login does. */
    public String accessToken(AccountService.Account account, String refreshToken) {
        Instant now = Instant.now();
        Instant loginEnds = db.sql("select expires_at from refresh_token where token_hash = ?")
                .param(hash(refreshToken)).query(OffsetDateTime.class).single().toInstant();
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .subject(Long.toString(account.id()))
                .claim("email", account.email())
                .claim("name", account.name())
                .claim("role", account.role())
                .issuedAt(now)
                .expiresAt(loginEnds)
                .build();
        return jwt.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims))
                .getTokenValue();
    }

    /** A refresh token for a new login. */
    public String newRefreshToken(long userId) {
        db.sql("delete from refresh_token where user_id = ? and expires_at < now()").param(userId).update();
        return store(userId, UUID.randomUUID(), OffsetDateTime.now().plus(SESSION_LIFE));
    }

    /**
     * Uses up a refresh token and gives the next one.
     *
     * @throws ApiException if it is unknown, expired or was used before; then the whole login is ended
     */
    public Renewed renew(String token) {
        String hash = hash(token);
        Stored stored = db.sql("""
                        update refresh_token set used_at = now()
                        where token_hash = ? and used_at is null and expires_at > now()
                        returning user_id, family, expires_at""")
                .param(hash).query(Stored.class).optional()
                // Two tabs can renew at the same moment, so allow a repeat for a few seconds.
                .or(() -> db.sql("""
                                select user_id, family, expires_at from refresh_token
                                where token_hash = ? and used_at > now() - interval '10 seconds'
                                  and expires_at > now()""")
                        .param(hash).query(Stored.class).optional())
                .orElse(null);
        if (stored == null) {
            revoke(token);
            throw new ApiException(HttpStatus.UNAUTHORIZED, "Please log in again");
        }
        return new Renewed(stored.userId(), store(stored.userId(), stored.family(), stored.expiresAt()));
    }

    /** Ends this login everywhere it was copied to. */
    public void revoke(String token) {
        db.sql("delete from refresh_token where family in (select family from refresh_token where token_hash = ?)")
                .param(hash(token)).update();
    }

    /** Ends every login of this account. */
    public void revokeAll(long userId) {
        db.sql("delete from refresh_token where user_id = ?").param(userId).update();
    }

    private String store(long userId, UUID family, OffsetDateTime expiresAt) {
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        db.sql("""
                        insert into refresh_token (token_hash, user_id, family, expires_at)
                        values (?, ?, ?, ?)""")
                .params(hash(token), userId, family, expiresAt).update();
        return token;
    }

    private static String hash(String token) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(token.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
