package com.fitconnect.profile;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Changing a password while logged in. */
@SpringBootTest(properties = "app.jwt-secret=test-only-secret-that-is-long-enough-123")
class PasswordChangeTest {

    @Autowired PasswordChangeService changes;
    @Autowired AccountService accounts;
    @Autowired PasswordLoginService passwords;
    @Autowired TokenService tokens;
    @Autowired JdbcClient db;

    private final String email = UUID.randomUUID() + "@example.com";
    private final String old = UUID.randomUUID().toString();
    private final String next = UUID.randomUUID().toString();

    @Test
    void theNewPasswordWorksAndOtherLoginsEnd() {
        long id = accounts.register("Test", email, old).id();
        String elsewhere = tokens.newRefreshToken(id);

        SessionService.Opened here = changes.change(id, old, next);

        assertThat(passwords.login(email, next).id()).isEqualTo(id);
        assertThatThrownBy(() -> passwords.login(email, old)).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> tokens.renew(elsewhere)).isInstanceOf(ApiException.class);
        assertThat(tokens.renew(here.refreshToken()).userId()).isEqualTo(id);
    }

    @Test
    void wrongGuessesAreRefusedWithoutEndingTheLoginAndThenLock() {
        long id = accounts.register("Test", email, old).id();
        for (int i = 0; i < LoginAttempts.MAX_FAILURES; i++) {
            assertThatThrownBy(() -> changes.change(id, "wrong-password", next))
                    .isInstanceOfSatisfying(ApiException.class,
                            e -> assertThat(e.status()).isEqualTo(HttpStatus.BAD_REQUEST));
        }
        assertThatThrownBy(() -> changes.change(id, old, next)).isInstanceOf(ApiException.class);
    }

    @Test
    void theAdminPasswordCannotBeChangedHere() {
        long id = accounts.register("Test", email, old).id();
        db.sql("update app_user set role = 'ADMIN' where id = ?").param(id).update();
        assertThatThrownBy(() -> changes.change(id, old, next)).isInstanceOf(ApiException.class);
        db.sql("delete from app_user where id = ?").param(id).update();
    }
}
