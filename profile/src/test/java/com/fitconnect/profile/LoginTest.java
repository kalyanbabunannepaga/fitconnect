package com.fitconnect.profile;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Passwords, refresh tokens and the account lock. */
@SpringBootTest(properties = "app.jwt-secret=test-only-secret-that-is-long-enough-123")
class LoginTest {

    @Autowired AccountService accounts;
    @Autowired PasswordLoginService passwords;
    @Autowired TokenService tokens;
    @Autowired JdbcClient db;

    private final String email = UUID.randomUUID() + "@example.com";
    private final String password = UUID.randomUUID().toString();

    @Test
    void aRefreshTokenIsReplacedOnEveryUse() {
        long id = accounts.register("Test", email, password).id();
        String first = tokens.newRefreshToken(id);
        String second = tokens.renew(first).refreshToken();
        assertThat(second).isNotEqualTo(first);
        assertThat(tokens.renew(second).userId()).isEqualTo(id);
    }

    @Test
    void reusingAnOldRefreshTokenEndsTheLogin() {
        long id = accounts.register("Test", email, password).id();
        String stolen = tokens.newRefreshToken(id);
        String current = tokens.renew(stolen).refreshToken();
        db.sql("update refresh_token set used_at = now() - interval '1 minute' "
                + "where user_id = ? and used_at is not null")
                .param(id).update();
        assertThatThrownBy(() -> tokens.renew(stolen)).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> tokens.renew(current)).isInstanceOf(ApiException.class);
    }

    @Test
    void logoutStopsTheRefreshToken() {
        String token = tokens.newRefreshToken(accounts.register("Test", email, password).id());
        tokens.revoke(token);
        assertThatThrownBy(() -> tokens.renew(token)).isInstanceOf(ApiException.class);
    }

    @Test
    void theRightPasswordLogsIn() {
        accounts.register("Test", email, password);
        assertThat(passwords.login(email.toUpperCase(), password).email()).isEqualTo(email);
    }

    @Test
    void fiveWrongPasswordsLockTheAccount() {
        accounts.register("Test", email, password);
        for (int i = 0; i < LoginAttempts.MAX_FAILURES; i++) {
            assertThatThrownBy(() -> passwords.login(email, "wrong-password")).isInstanceOf(ApiException.class);
        }
        assertThatThrownBy(() -> passwords.login(email, password)).isInstanceOf(ApiException.class);
    }

    /** Otherwise the login page would tell a stranger who is a member. */
    @Test
    void lockedWrongAndUnknownAllGetTheSameAnswer() {
        accounts.register("Test", email, password);
        for (int i = 0; i < LoginAttempts.MAX_FAILURES + 1; i++) {
            assertRefused(email);
        }
        assertRefused("nobody-" + email);
    }

    private void assertRefused(String address) {
        assertThatThrownBy(() -> passwords.login(address, "wrong-password"))
                .isInstanceOfSatisfying(ApiException.class, e -> {
                    assertThat(e.getMessage()).isEqualTo(PasswordLoginService.REFUSED);
                    assertThat(e.status()).isEqualTo(HttpStatus.UNAUTHORIZED);
                });
    }
}
