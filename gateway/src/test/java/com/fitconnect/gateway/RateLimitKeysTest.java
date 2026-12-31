package com.fitconnect.gateway;

import org.junit.jupiter.api.Test;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;

import java.net.InetSocketAddress;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** The login limit counts visitors by address, so a visitor must not be able to choose that address. */
class RateLimitKeysTest {

    @Test
    void addressHeadersAreIgnoredUnlessAProxyIsTrusted() {
        assertEquals("login:10.0.0.1", key(""));
    }

    @Test
    void onlyTheTrustedHeaderCounts() {
        assertEquals("login:203.0.113.7", key("CF-Connecting-IP"));
    }

    @Test
    void aMissingHeaderIsNotAWayRoundTheLimit() {
        assertEquals("login:unknown", key("X-Not-Sent"));
    }

    private static String key(String trustedHeader) {
        MockServerHttpRequest request = MockServerHttpRequest.get("/api/auth/login")
                .remoteAddress(new InetSocketAddress("10.0.0.1", 1234))
                .header("X-Forwarded-For", "9.9.9.9")
                .header("CF-Connecting-IP", "203.0.113.7").build();
        return new RateLimitKeys(trustedHeader).loginKey().resolve(MockServerWebExchange.from(request)).block();
    }
}
