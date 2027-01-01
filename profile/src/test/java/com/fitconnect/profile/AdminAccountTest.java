package com.fitconnect.profile;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** The admin account comes from settings, so changing them must not leave an old way in. */
@SpringBootTest(properties = "app.jwt-secret=test-only-secret-that-is-long-enough-123")
class AdminAccountTest {

    @Autowired JdbcClient db;
    @Autowired PasswordEncoder encoder;
    @Autowired TokenService tokens;
    @Autowired LoginAttempts attempts;
    @Autowired AccountService accounts;
    @Autowired PasswordLoginService passwords;

    private final String email = UUID.randomUUID() + "@example.com";
    private final String password = UUID.randomUUID().toString();

    @Test
    void createsTheAdmin() {
        start(password);
        assertThat(passwords.login(email, password).role()).isEqualTo("ADMIN");
    }

    /** Someone may have signed up with the admin's address before the admin did. */
    @Test
    void anEarlierMemberLoginDoesNotBecomeAnAdminLogin() {
        String theirs = tokens.newRefreshToken(accounts.register("Early", email, UUID.randomUUID().toString()).id());

        start(password);

        assertThatThrownBy(() -> tokens.renew(theirs)).isInstanceOf(ApiException.class);
    }

    @Test
    void changingThePasswordEndsOldLoginsButARestartDoesNot() {
        start(password);
        String login = tokens.newRefreshToken(passwords.login(email, password).id());

        start(password);
        String renewed = tokens.renew(login).refreshToken();
        assertThat(renewed).isNotBlank();

        start(UUID.randomUUID().toString());
        assertThatThrownBy(() -> tokens.renew(renewed)).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> passwords.login(email, password)).isInstanceOf(ApiException.class);
    }

    /** Otherwise moving the admin to another address would leave the old password working. */
    @Test
    void anAdminFromEarlierSettingsBecomesAMember() {
        start(password);
        String login = tokens.newRefreshToken(passwords.login(email, password).id());

        new AdminAccountInitializer(db, encoder, tokens, attempts, "new-" + email, password).run(null);

        assertThat(passwords.login(email, password).role()).isEqualTo("MEMBER");
        assertThat(passwords.login("new-" + email, password).role()).isEqualTo("ADMIN");
        assertThatThrownBy(() -> tokens.renew(login)).isInstanceOf(ApiException.class);
    }

    @Test
    void onlyAnAddressThatCannotGetEmailSkipsTheCode() {
        start(password);
        assertThat(confirmed(email)).isFalse();

        String local = UUID.randomUUID() + "@fitconnect.local";
        new AdminAccountInitializer(db, encoder, tokens, attempts, local, password).run(null);
        assertThat(confirmed(local)).isTrue();
    }

    private boolean confirmed(String address) {
        return db.sql("select confirmed from app_user where email = ?").param(address).query(Boolean.class).single();
    }

    @Test
    void aShortPasswordCreatesNoAdmin() {
        assertThatCode(() -> start("short")).doesNotThrowAnyException();
        assertThatThrownBy(() -> passwords.login(email, "short")).isInstanceOf(ApiException.class);
    }

    private void start(String adminPassword) {
        new AdminAccountInitializer(db, encoder, tokens, attempts, email, adminPassword).run(null);
    }
}
