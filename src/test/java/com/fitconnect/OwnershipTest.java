package com.fitconnect;

import com.fitconnect.booking.Booking;
import com.fitconnect.booking.BookingService;
import com.fitconnect.booking.CheckoutService;
import com.fitconnect.membership.MembershipService;
import com.fitconnect.payment.SimulatedGateway;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.util.UUID;

import static org.hamcrest.Matchers.hasSize;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Knowing the number of someone else's booking must be worth nothing, even to another paying member. */
@SpringBootTest(properties = "app.outbox.poll-ms=3600000")
@AutoConfigureMockMvc
class OwnershipTest {

    @Autowired MockMvc web;
    @Autowired CheckoutService checkout;
    @Autowired BookingService bookings;
    @Autowired MembershipService memberships;
    @Autowired SimulatedGateway gateway;
    @Autowired JdbcClient db;

    private final String owner = UUID.randomUUID() + "@example.com";
    private final String stranger = UUID.randomUUID() + "@example.com";
    private Booking booking;
    private long otherSlot;

    @BeforeEach
    void theOwnerHoldsASeat() {
        memberships.startTrial(owner);
        memberships.startTrial(stranger);
        long slot = newSlot();
        otherSlot = newSlot();
        booking = checkout.start(UUID.randomUUID().toString(), slot, owner);
    }

    @Test
    void aStrangerDoesNotSeeIt() throws Exception {
        web.perform(as(stranger, get("/api/bookings"))).andExpect(jsonPath("$", hasSize(0)));
        web.perform(as(owner, get("/api/bookings"))).andExpect(jsonPath("$", hasSize(1)));
    }

    @Test
    void aStrangerCannotPayForIt() throws Exception {
        var approval = gateway.approve(booking.orderId());
        web.perform(as(stranger, post("/api/bookings/{id}/simulate-payment", booking.id())))
                .andExpect(status().isNotFound());
        web.perform(as(stranger, post("/api/bookings/{id}/confirm", booking.id()))
                        .content("{\"paymentId\":\"%s\",\"signature\":\"%s\"}"
                                .formatted(approval.paymentId(), approval.signature())))
                .andExpect(status().isNotFound());
        assertEquals("PENDING", bookings.find(booking.id(), owner).status());
    }

    @Test
    void aStrangerCannotMoveOrCancelIt() throws Exception {
        var approval = gateway.approve(booking.orderId());
        checkout.confirm(booking.id(), owner, approval.paymentId(), approval.signature());

        web.perform(as(stranger, put("/api/bookings/{id}/slot", booking.id()))
                .content("{\"sessionId\":" + otherSlot + "}")).andExpect(status().isNotFound());
        web.perform(as(stranger, delete("/api/bookings/{id}", booking.id()))).andExpect(status().isNotFound());

        Booking after = bookings.find(booking.id(), owner);
        assertEquals("CONFIRMED", after.status());
        assertEquals(booking.sessionId(), after.sessionId());
    }

    private long newSlot() {
        return db.sql("""
                insert into class_session (title, trainer, starts_at, capacity, demo)
                values ('Owned', 'm', now() + interval '1 day', 5, true) returning id""")
                .query(Long.class).single();
    }

    private static MockHttpServletRequestBuilder as(String email, MockHttpServletRequestBuilder request) {
        return request.contentType(MediaType.APPLICATION_JSON).with(jwt().jwt(token -> token
                .subject(Integer.toString(email.hashCode() & Integer.MAX_VALUE))
                .claim("email", email).claim("name", "Test").claim("role", "MEMBER")));
    }
}
