package com.fitconnect.profile;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.oauth2.jwt.JwtDecoder;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/** A login ends at a fixed time, however often it is renewed. */
@SpringBootTest(properties = "app.jwt-secret=test-only-secret-that-is-long-enough-123")
class SessionLimitTest {

    @Autowired AccountService accounts;
    @Autowired TokenService tokens;
    @Autowired JdbcClient db;
    @Autowired JwtDecoder decoder;

    @Test
    void renewingDoesNotMakeALoginLastLonger() {
        long id = accounts.register("Test", UUID.randomUUID() + "@example.com", UUID.randomUUID().toString()).id();
        String first = tokens.newRefreshToken(id);

        tokens.renew(tokens.renew(first).refreshToken());

        int endTimes = db.sql("select count(distinct expires_at) from refresh_token where user_id = ?")
                .param(id).query(Integer.class).single();
        assertThat(endTimes).isEqualTo(1);
    }

    @Test
    void aLoginAndItsAccessTokensEndAfterFifteenMinutes() {
        AccountService.Account account = accounts.register("Test",
                UUID.randomUUID() + "@example.com", UUID.randomUUID().toString());
        String refresh = tokens.newRefreshToken(account.id());

        Instant ends = decoder.decode(tokens.accessToken(account, refresh)).getExpiresAt();
        assertThat(ends).isBetween(Instant.now().plus(14, ChronoUnit.MINUTES),
                Instant.now().plus(15, ChronoUnit.MINUTES));

        String renewed = tokens.renew(refresh).refreshToken();
        assertThat(decoder.decode(tokens.accessToken(account, renewed)).getExpiresAt()).isEqualTo(ends);
    }
}
