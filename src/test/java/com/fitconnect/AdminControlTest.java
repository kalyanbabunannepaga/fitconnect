package com.fitconnect;

import com.fitconnect.booking.BookingService;
import com.fitconnect.booking.CheckoutService;
import com.fitconnect.booking.ClassScheduleService;
import com.fitconnect.common.ApiException;
import com.fitconnect.membership.MembershipService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** What the admin changes must reach the members it concerns. */
@SpringBootTest(properties = "app.outbox.poll-ms=3600000")
class AdminControlTest {

    @Autowired ClassScheduleService schedule;
    @Autowired CheckoutService checkout;
    @Autowired BookingService bookings;
    @Autowired MembershipService memberships;
    @Autowired JdbcClient db;

    private final String email = UUID.randomUUID() + "@example.com";

    @Test
    void cancellingAClassCancelsItsBookingsAndClosesIt() {
        memberships.grant(email);
        assertTrue(memberships.status(email).active());
        long slot = db.sql("""
                insert into class_session (title, trainer, starts_at, capacity)
                values ('AdminCancel', 'm', now() + interval '2 days', 5) returning id""")
                .query(Long.class).single();
        checkout.start(UUID.randomUUID().toString(), slot, email);

        schedule.cancel(slot);

        assertEquals("CANCELLED", bookings.mine(email).get(0).status());
        assertThrows(ApiException.class, () -> checkout.start(UUID.randomUUID().toString(), slot, email));
    }

    @Test
    void seatsCannotGoBelowTheNumberBooked() {
        memberships.grant(email);
        long slot = db.sql("""
                insert into class_session (title, trainer, starts_at, capacity)
                values ('AdminSeats', 'm', now() + interval '2 days', 5) returning id""")
                .query(Long.class).single();
        checkout.start(UUID.randomUUID().toString(), slot, email);

        schedule.setCapacity(slot, 1);

        assertThrows(ApiException.class, () -> schedule.setCapacity(slot, 0));
    }
}
