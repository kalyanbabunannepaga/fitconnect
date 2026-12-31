package com.fitconnect.gateway;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.reactive.AutoConfigureWebTestClient;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.reactive.server.WebTestClient;

/** Requests that are refused at the gateway, so no service or Redis is needed. */
@SpringBootTest(properties = "app.jwt-secret=test-only-secret-that-is-long-enough-123",
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureWebTestClient
class GatewaySecurityTest {

    @Autowired WebTestClient web;

    @Test
    void everyReplyCarriesTheContentPolicy() {
        web.get().uri("/api/bookings").exchange()
                .expectHeader().valueEquals("Content-Security-Policy", SecurityConfig.CONTENT_POLICY);
    }

    @Test
    void bookingsNeedALogin() {
        web.get().uri("/api/bookings").exchange().expectStatus().isUnauthorized();
    }

    @Test
    void forgedTokensAreRefused() {
        web.get().uri("/api/bookings").header("Authorization", "Bearer not-a-real-token")
                .exchange().expectStatus().isUnauthorized();
    }

    @Test
    void aiAppsNeedALogin() {
        web.post().uri("/mcp").exchange().expectStatus().isUnauthorized();
    }

    @Test
    void internalEndpointsAreClosed() {
        web.get().uri("/actuator/env").exchange().expectStatus().isUnauthorized();
    }
}
