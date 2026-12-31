package com.fitconnect.auth;

import org.springframework.security.oauth2.jwt.Jwt;

/** Who is asking. Always read from the signed login token, never from the request. */
public record CurrentUser(long id, String email, String name, boolean admin) {

    /** Reads the person out of a token whose signature was already checked. */
    public static CurrentUser from(Jwt jwt) {
        return new CurrentUser(Long.parseLong(jwt.getSubject()), jwt.getClaimAsString("email"),
                jwt.getClaimAsString("name"), "ADMIN".equals(jwt.getClaimAsString("role")));
    }
}
