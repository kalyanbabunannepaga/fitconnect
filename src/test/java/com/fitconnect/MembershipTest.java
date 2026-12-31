package com.fitconnect;

import com.fitconnect.booking.CheckoutService;
import com.fitconnect.common.ApiException;
import com.fitconnect.membership.MembershipService;
import com.fitconnect.payment.SimulatedGateway;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** Trials, purchases and what only members may do. */
@SpringBootTest(properties = "app.outbox.poll-ms=3600000")
class MembershipTest {

    @Autowired MembershipService memberships;
    @Autowired CheckoutService checkout;
    @Autowired SimulatedGateway gateway;
    @Autowired JdbcClient db;

    @Test
    void onlyMembersCanBook() {
        String email = UUID.randomUUID() + "@example.com";
        long slot = db.sql("""
                insert into class_session (title, trainer, starts_at, capacity, demo)
                values ('m', 'm', now() + interval '1 day', 1, true) returning id""").query(Long.class).single();
        assertThrows(ApiException.class, () -> checkout.start(UUID.randomUUID().toString(), slot, email));

        var order = memberships.start(email);
        assertEquals(order.id(), memberships.start(email).id());
        assertThrows(ApiException.class, () -> memberships.confirm(order.id(), email, "pay", "forged"));

        var approval = gateway.approve(order.orderId());
        var first = memberships.confirm(order.id(), email, approval.paymentId(), approval.signature());
        var again = memberships.confirm(order.id(), email, approval.paymentId(), approval.signature());
        assertEquals(first.validUntil(), again.validUntil());
        assertEquals("PENDING", checkout.start(UUID.randomUUID().toString(), slot, email).status());

        db.sql("update membership set valid_until = now() - interval '1 day' where member_email = ?")
                .param(email).update();
        assertThrows(ApiException.class, () -> memberships.requireActive(email));
    }

    @Test
    void cancellingEndsAccessAndDoesNotBringBackTheTrial() {
        String email = UUID.randomUUID() + "@example.com";
        assertThrows(ApiException.class, () -> memberships.cancel(email));
        memberships.startTrial(email);

        var after = memberships.cancel(email);

        assertEquals(false, after.active());
        assertEquals(false, after.trialAvailable());
        assertThrows(ApiException.class, () -> memberships.requireActive(email));
    }

    @Test
    void freeTrialIsGivenOnce() {
        String email = UUID.randomUUID() + "@example.com";
        assertEquals(true, memberships.status(email).trialAvailable());
        assertEquals(true, memberships.startTrial(email).active());
        assertEquals(false, memberships.status(email).trialAvailable());
        assertThrows(ApiException.class, () -> memberships.startTrial(email));
        db.sql("update membership set valid_until = now() - interval '1 day' where member_email = ?")
                .param(email).update();
        assertThrows(ApiException.class, () -> memberships.startTrial(email));
    }
}
