package com.fitconnect;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;

import java.util.UUID;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Which doors are open to whom. */
@SpringBootTest(properties = "app.outbox.poll-ms=3600000")
@AutoConfigureMockMvc
class SecurityTest {

    @Autowired MockMvc web;

    @Test
    void visitorsCanSeeSlotsButNotBookings() throws Exception {
        web.perform(get("/api/sessions")).andExpect(status().isOk());
        web.perform(get("/api/bookings")).andExpect(status().isUnauthorized());
    }

    @Test
    void membersCannotUseAdminPages() throws Exception {
        var member = jwt()
                .jwt(t -> t.subject("1").claim("email", UUID.randomUUID() + "@example.com")
                        .claim("name", "Test").claim("role", "MEMBER"))
                .authorities(new SimpleGrantedAuthority("ROLE_MEMBER"));
        web.perform(get("/api/bookings").with(member)).andExpect(status().isOk());
        web.perform(get("/api/admin/threads").with(member))
                .andExpect(status().isForbidden());
    }

    /** The gateway closes these too, but this service must not depend on that. */
    @Test
    void onlyTheHealthCheckIsOpenToMonitoring() throws Exception {
        web.perform(get("/actuator/health")).andExpect(status().isOk());
        web.perform(get("/actuator")).andExpect(status().isUnauthorized());
        web.perform(get("/actuator/env")).andExpect(status().isUnauthorized());
        web.perform(get("/actuator/health/db")).andExpect(status().isUnauthorized());
    }
}
