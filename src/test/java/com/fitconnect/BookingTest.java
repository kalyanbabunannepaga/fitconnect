package com.fitconnect;

import com.fitconnect.booking.Booking;
import com.fitconnect.booking.BookingService;
import com.fitconnect.booking.CheckoutService;
import com.fitconnect.booking.HoldExpiry;
import com.fitconnect.booking.RefundService;
import com.fitconnect.common.ApiException;
import com.fitconnect.demo.RaceService;
import com.fitconnect.events.EventPublisher;
import com.fitconnect.events.OutboxRelay;
import com.fitconnect.membership.MembershipService;
import com.fitconnect.payment.SimulatedGateway;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;

/** Runs against a real PostgreSQL database. The relay timer is slowed so tests call it themselves. */
@SpringBootTest(properties = "app.outbox.poll-ms=3600000")
class BookingTest {

    @Autowired BookingService bookings;
    @Autowired CheckoutService checkout;
    @Autowired HoldExpiry holds;
    @Autowired RefundService refunds;
    @Autowired MembershipService memberships;
    @Autowired SimulatedGateway gateway;
    @Autowired RaceService race;
    @Autowired OutboxRelay relay;
    @Autowired JdbcClient db;
    @MockitoBean EventPublisher publisher;

    @BeforeEach
    void clean() {
        db.sql("delete from outbox_event").update();
    }

    private long newClass(String title, int seats) {
        return db.sql("""
                        insert into class_session (title, trainer, starts_at, capacity, demo)
                        values (?, 't', now() + interval '1 day', ?, true) returning id""")
                .params(title, seats).query(Long.class).single();
    }

    private static String key() {
        return UUID.randomUUID().toString();
    }

    private int count(String sql, Object param) {
        return db.sql(sql).param(param).query(Integer.class).single();
    }

    private int seatsTaken(long sessionId) {
        return count("select booked from class_session where id = ?", sessionId);
    }

    private void subscribe(String email) {
        db.sql("""
                insert into membership (id, member_email, amount_paise, status, valid_until)
                values (?, ?, 0, 'ACTIVE', now() + interval '1 day')""").params(UUID.randomUUID(), email).update();
    }

    private Booking paid(long sessionId, String email) {
        subscribe(email);
        Booking held = checkout.start(key(), sessionId, email);
        var approval = gateway.approve(held.orderId());
        return checkout.confirm(held.id(), email, approval.paymentId(), approval.signature());
    }

    @Test
    void neverSellsMoreSeatsThanCapacity() throws Exception {
        var result = race.race();
        assertEquals(20, result.confirmed());
        assertEquals(180, result.rejectedFull());
        assertEquals(20, result.seatsTaken());
    }

    @Test
    void sameKeySentTogetherHoldsOneSeat() throws Exception {
        long id = newClass("t", 10);
        String key = key();
        List<Future<Booking>> results = new ArrayList<>();
        try (var pool = Executors.newVirtualThreadPerTaskExecutor()) {
            for (int i = 0; i < 20; i++) {
                results.add(pool.submit(() -> bookings.hold(key, id, "a@example.com")));
            }
        }
        var ids = new HashSet<UUID>();
        for (var result : results) {
            ids.add(result.get().id());
        }
        assertEquals(1, ids.size());
        assertEquals(1, seatsTaken(id));
    }

    @Test
    void reusingKeyForAnotherRequestIsRejected() {
        long id = newClass("t", 5);
        String key = key();
        bookings.hold(key, id, "a@example.com");
        assertThrows(ApiException.class, () -> bookings.hold(key, id, "b@example.com"));
    }

    @Test
    void wrongSignatureDoesNotConfirm() {
        subscribe("a@example.com");
        Booking held = checkout.start(key(), newClass("t", 1), "a@example.com");
        assertThrows(ApiException.class, () -> checkout.confirm(held.id(), "a@example.com", "pay", "forged"));
        assertEquals("PENDING", bookings.find(held.id(), "a@example.com").status());
    }

    @Test
    void confirmingTwiceSendsOneEvent() {
        subscribe("a@example.com");
        Booking held = checkout.start(key(), newClass("t", 1), "a@example.com");
        var approval = gateway.approve(held.orderId());
        checkout.confirm(held.id(), "a@example.com", approval.paymentId(), approval.signature());
        checkout.confirm(held.id(), "a@example.com", approval.paymentId(), approval.signature());
        assertEquals(1, count("select count(*) from outbox_event where aggregate_id = ?", held.id()));
    }

    @Test
    void unpaidHoldExpiresAndFreesTheSeat() {
        long id = newClass("t", 1);
        Booking held = bookings.hold(key(), id, "a@example.com");
        db.sql("update booking set created_at = now() - interval '11 minutes' where id = ?")
                .param(held.id()).update();
        holds.expireHolds();
        assertEquals("EXPIRED", bookings.find(held.id(), "a@example.com").status());
        assertEquals(0, seatsTaken(id));
    }

    @Test
    void reschedulingMovesTheSeat() {
        long from = newClass("yoga-x", 1);
        long to = newClass("yoga-x", 1);
        Booking booking = paid(from, "a@example.com");
        bookings.reschedule(booking.id(), "a@example.com", to);
        assertEquals(0, seatsTaken(from));
        assertEquals(1, seatsTaken(to));
    }

    @Test
    void reschedulingIntoAFullSlotChangesNothing() {
        long from = newClass("yoga-y", 1);
        long full = newClass("yoga-y", 1);
        Booking booking = paid(from, "a@example.com");
        paid(full, "b@example.com");
        assertThrows(ApiException.class, () -> bookings.reschedule(booking.id(), "a@example.com", full));
        assertEquals(1, seatsTaken(from));
        assertEquals(1, seatsTaken(full));
    }

    @Test
    void cancellingRefundsAndFreesTheSeatOnce() {
        long id = newClass("t", 1);
        Booking booking = paid(id, "a@example.com");
        checkout.cancel(booking.id(), "a@example.com");
        assertThrows(ApiException.class, () -> checkout.cancel(booking.id(), "a@example.com"));
        assertEquals(0, seatsTaken(id));
        assertEquals(1, count("select count(*) from payment where status = 'REFUNDED' and booking_id = ?",
                booking.id()));
    }

    @Test
    void aRefundLeftPendingIsTriedAgain() {
        Booking booking = paid(newClass("t", 1), "a@example.com");
        checkout.cancel(booking.id(), "a@example.com");
        db.sql("update payment set status = 'REFUND_PENDING', refund_after = now() where booking_id = ?")
                .param(booking.id()).update();
        refunds.retry();
        assertEquals(1, count("select count(*) from payment where status = 'REFUNDED' and booking_id = ?",
                booking.id()));
    }

    @Test
    void freeDaysGivenTogetherAllCount() throws Exception {
        String email = UUID.randomUUID() + "@example.com";
        try (var pool = Executors.newVirtualThreadPerTaskExecutor()) {
            for (int i = 0; i < 5; i++) {
                pool.submit(() -> memberships.grant(email));
            }
        }
        assertEquals(1, count("""
                select count(*) from (select max(valid_until) as until from membership where member_email = ?) m
                where until > now() + interval '149 days'""", email));
    }

    @Test
    void failedEventIsRetriedThenMarkedDead() throws Exception {
        doThrow(new IllegalStateException("broker down")).when(publisher).publish(any(), any(), any());
        Booking booking = paid(newClass("t", 1), "a@example.com");
        for (int i = 0; i < 5; i++) {
            db.sql("update outbox_event set next_attempt_at = now()").update();
            relay.relay();
        }
        assertEquals(1, count("select count(*) from outbox_event where status = 'DEAD' and aggregate_id = ?",
                booking.id()));
    }
}
