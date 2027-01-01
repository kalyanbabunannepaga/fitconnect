package com.fitconnect.profile;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.after;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Every account proves its address once. The real sender is replaced, so tests send no email. */
@SpringBootTest(properties = "app.jwt-secret=test-only-secret-that-is-long-enough-123")
class EmailConfirmationTest {

    @Autowired EmailConfirmationService logins;
    @Autowired LoginCodeService codes;
    @Autowired SignupCodeService signupCodes;
    @Autowired SignupService signups;
    @Autowired PasswordResetService resets;
    @Autowired AccountService accounts;
    @Autowired JdbcClient db;
    @MockitoBean MessageSender sender;

    private final String email = UUID.randomUUID() + "@example.com";
    private final String password = UUID.randomUUID().toString();

    @BeforeEach
    void emailIsSetUp() {
        when(sender.ready()).thenReturn(true);
    }

    @Test
    void anOlderAccountIsAskedForACodeOnce() {
        accounts.register("Test", email, password);
        assertCodeNeeded();
        String code = sentCode();
        String wrong = code.equals("000000") ? "000001" : "000000";
        assertThatThrownBy(() -> logins.login(email, password, wrong)).hasMessage("Wrong or expired code");

        assertThat(logins.login(email, password, code).orElseThrow().email()).isEqualTo(email);
        assertThat(logins.login(email, password, null).orElseThrow().email()).isEqualTo(email);
    }

    @Test
    void aWrongPasswordSendsNoCodeAndSaysNothing() {
        accounts.register("Test", email, password);
        assertThatThrownBy(() -> logins.login(email, "wrong-password", null))
                .hasMessage(PasswordLoginService.REFUSED);
        verify(sender, after(500).never()).send(anyString(), anyString(), anyString());
    }

    /** The right password must not reset the count of wrong codes. */
    @Test
    void wrongCodesLockTheAccount() {
        accounts.register("Test", email, password);
        assertCodeNeeded();
        String code = sentCode();
        String wrong = code.equals("000000") ? "000001" : "000000";
        for (int i = 0; i < LoginAttempts.MAX_FAILURES; i++) {
            assertThatThrownBy(() -> logins.login(email, password, wrong)).isInstanceOf(ApiException.class);
        }
        assertThatThrownBy(() -> logins.login(email, password, code)).hasMessage(PasswordLoginService.REFUSED);
    }

    /** A stranger may have chosen the password, so the owner's code alone must not confirm the account. */
    @Test
    void aCodeWithoutThePasswordDoesNotConfirm() {
        long id = accounts.register("Test", email, password).id();
        codes.request(email);
        codes.verify(email, sentCode());
        db.sql("delete from login_code where user_id = ?").param(id).update();
        assertCodeNeeded();
    }

    @Test
    void signingUpWithACodeConfirms() {
        signupCodes.request(email);
        signups.register("Test", email, password, sentCode());
        assertThat(logins.login(email, password, null).orElseThrow().email()).isEqualTo(email);
    }

    @Test
    void resettingThePasswordConfirms() {
        accounts.register("Test", email, UUID.randomUUID().toString());
        codes.request(email);
        resets.reset(email, sentCode(), password);
        assertThat(logins.login(email, password, null).orElseThrow().email()).isEqualTo(email);
    }

    @Test
    void aBlockedAccountGetsNoCode() {
        accounts.setBlocked(accounts.register("Test", email, password).id(), true);
        assertThatThrownBy(() -> logins.login(email, password, null)).hasMessageContaining("blocked");
        verify(sender, never()).send(anyString(), anyString(), anyString());
    }

    @Test
    void withoutEmailThePasswordIsEnough() {
        when(sender.ready()).thenReturn(false);
        accounts.register("Test", email, password);
        assertThat(logins.login(email, password, null).orElseThrow().email()).isEqualTo(email);
    }

    private void assertCodeNeeded() {
        assertThat(logins.login(email, password, null)).isEmpty();
    }

    private String sentCode() {
        ArgumentCaptor<String> text = ArgumentCaptor.forClass(String.class);
        verify(sender, timeout(2000)).send(eq(email), anyString(), text.capture());
        Matcher digits = Pattern.compile("\\d{6}").matcher(text.getValue());
        assertThat(digits.find()).isTrue();
        return digits.group();
    }
}
