package com.fitconnect.profile;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Blocking must end the logins a member has and prevent new ones. */
@SpringBootTest(properties = "app.jwt-secret=test-only-secret-that-is-long-enough-123")
class BlockMemberTest {

    @Autowired AccountService accounts;
    @Autowired AdminMemberController admin;
    @Autowired TokenService tokens;
    @Autowired SessionService sessions;
    @Autowired JdbcClient db;

    @Test
    void aBlockedMemberLosesTheLogin() {
        long id = accounts.register("Test", UUID.randomUUID() + "@example.com", UUID.randomUUID().toString()).id();
        String token = tokens.newRefreshToken(id);

        admin.block(id, new AdminMemberController.Block(true));

        assertThatThrownBy(() -> accounts.requireAllowed(id)).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> tokens.renew(token)).isInstanceOf(ApiException.class);

        admin.block(id, new AdminMemberController.Block(false));
        assertThatCode(() -> accounts.requireAllowed(id)).doesNotThrowAnyException();
    }

    @Test
    void noTokenIsMadeForABlockedMember() {
        AccountService.Account account = accounts.register("Test",
                UUID.randomUUID() + "@example.com", UUID.randomUUID().toString());
        admin.block(account.id(), new AdminMemberController.Block(true));

        assertThatThrownBy(() -> sessions.open(account)).isInstanceOf(ApiException.class);

        assertThat(db.sql("select count(*) from refresh_token where user_id = ?")
                .param(account.id()).query(Integer.class).single()).isZero();
    }
}
