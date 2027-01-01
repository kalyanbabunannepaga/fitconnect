package com.fitconnect.profile;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** What a browser sees of a password change: who may ask, what is refused and what comes back. */
@SpringBootTest(properties = "app.jwt-secret=test-only-secret-that-is-long-enough-123")
@AutoConfigureMockMvc
class PasswordChangeWebTest {

    @Autowired MockMvc web;
    @Autowired AccountService accounts;
    @Autowired PasswordLoginService passwords;

    private final String email = UUID.randomUUID() + "@example.com";
    private final String old = UUID.randomUUID().toString();
    private final String next = UUID.randomUUID().toString();

    @Test
    void withoutALoginNothingChanges() throws Exception {
        accounts.register("Test", email, old);
        web.perform(put("/api/profile/password").contentType(MediaType.APPLICATION_JSON).content(body(old, next)))
                .andExpect(status().isUnauthorized());
        assertThat(passwords.login(email, old)).isNotNull();
    }

    @Test
    void aShortNewPasswordIsRefused() throws Exception {
        long id = accounts.register("Test", email, old).id();
        change(id, body(old, "short")).andExpect(status().isBadRequest());
        assertThat(passwords.login(email, old)).isNotNull();
    }

    @Test
    void aChangeAnswersWithAFreshLoginCookie() throws Exception {
        long id = accounts.register("Test", email, old).id();
        change(id, body(old, next)).andExpect(status().isOk())
                .andExpect(header().exists(HttpHeaders.SET_COOKIE));
        assertThat(passwords.login(email, next).id()).isEqualTo(id);
    }

    private ResultActions change(long id, String json) throws Exception {
        return web.perform(put("/api/profile/password").with(jwt().jwt(j -> j.subject(Long.toString(id))))
                .contentType(MediaType.APPLICATION_JSON).content(json));
    }

    private static String body(String current, String replacement) {
        return "{\"current\":\"%s\",\"next\":\"%s\"}".formatted(current, replacement);
    }
}
