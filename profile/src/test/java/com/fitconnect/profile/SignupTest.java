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
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** The real sender is replaced, so tests send no email. */
@SpringBootTest(properties = "app.jwt-secret=test-only-secret-that-is-long-enough-123")
class SignupTest {

    @Autowired AuthController auth;
    @Autowired AccountService accounts;
    @Autowired PasswordLoginService passwords;
    @Autowired SignupCodeService signups;
    @MockitoBean MessageSender sender;

    private final String email = UUID.randomUUID() + "@example.com";
    private final String password = UUID.randomUUID().toString();

    @BeforeEach
    void emailIsSetUp() {
        when(sender.ready()).thenReturn(true);
    }

    @Test
    void anAccountNeedsTheCodeFromTheEmail() {
        assertThatThrownBy(() -> register(null)).hasMessage("Wrong or expired code");

        signups.request(email);
        Matcher digits = Pattern.compile("\\d{6}").matcher(sentText());
        assertThat(digits.find()).isTrue();
        String wrong = digits.group().equals("000000") ? "000001" : "000000";
        assertThatThrownBy(() -> register(wrong)).hasMessage("Wrong or expired code");

        register(digits.group());
        assertThat(passwords.login(email, password).email()).isEqualTo(email);
    }

    @Test
    void anExistingMemberIsToldByEmailAndGetsNoCode() {
        accounts.register("Test", email, password);
        signups.request(email);
        assertThat(sentText()).contains("you already have one").doesNotContainPattern("\\d{6}");
    }

    private void register(String code) {
        auth.register(new AuthController.Register("Test", email, password, code));
    }

    private String sentText() {
        ArgumentCaptor<String> text = ArgumentCaptor.forClass(String.class);
        verify(sender, timeout(2000)).send(eq(email), anyString(), text.capture());
        return text.getValue();
    }
}
