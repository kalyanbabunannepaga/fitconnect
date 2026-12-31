package com.fitconnect.profile;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;

import java.time.Duration;

/** The refresh cookie. Page scripts cannot read it, other sites cannot send it, and only the login paths get it. */
@Component
public class SessionCookie {

    /** The cookie's name, also used to read it back. */
    public static final String NAME = "fc_refresh";

    private final boolean secure;

    public SessionCookie(@Value("${app.cookie-secure}") boolean secure) {
        this.secure = secure;
    }

    /** A Set-Cookie value that keeps the refresh token for as long as a login can last. */
    public String holding(String refreshToken) {
        return build(refreshToken, TokenService.SESSION_LIFE);
    }

    /** A Set-Cookie value that removes the cookie. */
    public String removed() {
        return build("", Duration.ZERO);
    }

    private String build(String value, Duration life) {
        return ResponseCookie.from(NAME, value).httpOnly(true).secure(secure)
                .sameSite("Strict").path("/api/auth").maxAge(life).build().toString();
    }
}
