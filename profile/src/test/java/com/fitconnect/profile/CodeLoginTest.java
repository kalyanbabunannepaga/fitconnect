package com.fitconnect.profile;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.after;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** The real sender is replaced, so tests send no email. */
@SpringBootTest(properties = "app.jwt-secret=test-only-secret-that-is-long-enough-123")
class CodeLoginTest {

    @Autowired LoginCodeService codes;
    @Autowired AccountService accounts;
    @Autowired PasswordLoginService passwords;
    @Autowired AuthController auth;
    @Autowired TokenService tokens;
    @Autowired org.springframework.jdbc.core.simple.JdbcClient db;
    @MockitoBean MessageSender sender;

    private final String email = UUID.randomUUID() + "@example.com";

    @BeforeEach
    void anAccount() {
        when(sender.ready()).thenReturn(true);
        accounts.register("Test", email, UUID.randomUUID().toString());
    }

    @Test
    void aCodeLogsInOnce() {
        String code = requestCode();
        assertThat(codes.verify(email, code).email()).isEqualTo(email);
        assertThatThrownBy(() -> codes.verify(email, code)).hasMessage("Wrong or expired code");
    }

    @Test
    void aCodeSetsANewPasswordAndEndsOldLogins() {
        long id = codes.verify(email, requestCode()).id();
        String oldLogin = tokens.newRefreshToken(id);
        db.sql("delete from login_code where user_id = ?").param(id).update();
        org.mockito.Mockito.clearInvocations(sender);
        String password = UUID.randomUUID().toString();

        auth.resetPassword(new AuthController.Reset(email, requestCode(), password));

        assertThat(passwords.login(email, password).id()).isEqualTo(id);
        assertThatThrownBy(() -> tokens.renew(oldLogin)).isInstanceOf(ApiException.class);
    }

    @Test
    void fiveWrongCodesLockTheAccount() {
        String code = requestCode();
        String wrong = code.equals("000000") ? "000001" : "000000";
        for (int i = 0; i < LoginCodeService.MAX_ATTEMPTS; i++) {
            assertThatThrownBy(() -> codes.verify(email, wrong)).isInstanceOf(ApiException.class);
        }
        assertThatThrownBy(() -> codes.verify(email, code)).isInstanceOf(ApiException.class);
    }

    @Test
    void anUnknownAddressGetsNoEmail() {
        codes.request("nobody-" + email);
        verify(sender, after(500).never()).send(anyString(), anyString(), anyString());
    }

    @Test
    void aSecondCodeWithinAMinuteIsNotSent() {
        requestCode();
        codes.request(email);
        verify(sender, after(500).times(1)).send(eq(email), anyString(), anyString());
    }

    private String requestCode() {
        codes.request(email);
        ArgumentCaptor<String> text = ArgumentCaptor.forClass(String.class);
        verify(sender, timeout(2000)).send(eq(email), anyString(), text.capture());
        Matcher digits = Pattern.compile("\\d{6}").matcher(text.getValue());
        assertThat(digits.find()).isTrue();
        return digits.group();
    }
}
