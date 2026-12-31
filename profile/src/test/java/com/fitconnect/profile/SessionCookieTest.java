package com.fitconnect.profile;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** The cookie that can renew a login must stay out of reach of scripts and other sites. */
class SessionCookieTest {

    @Test
    void theCookieIsLockedDown() {
        assertThat(new SessionCookie(true).holding("token"))
                .contains("fc_refresh=token", "HttpOnly", "Secure", "SameSite=Strict", "Path=/api/auth",
                        "Max-Age=900");
    }

    @Test
    void secureIsLeftOutOnlyWhenSwitchedOff() {
        assertThat(new SessionCookie(false).holding("token")).doesNotContain("Secure");
    }

    @Test
    void loggingOutRemovesIt() {
        assertThat(new SessionCookie(true).removed()).contains("fc_refresh=;", "Max-Age=0");
    }
}
