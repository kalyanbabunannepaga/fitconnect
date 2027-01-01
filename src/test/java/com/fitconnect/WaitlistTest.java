package com.fitconnect;

import com.fitconnect.booking.Booking;
import com.fitconnect.booking.CheckoutService;
import com.fitconnect.booking.ClassScheduleService;
import com.fitconnect.booking.HoldExpiry;
import com.fitconnect.booking.Waitlist;
import com.fitconnect.common.ApiException;
import com.fitconnect.demo.TraceService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** A freed seat goes to the person waiting longest, and moves on if they do not pay. */
@SpringBootTest(properties = "app.outbox.poll-ms=3600000")
class WaitlistTest {

    @Autowired Waitlist waitlist;
    @Autowired CheckoutService checkout;
    @Autowired ClassScheduleService schedule;
    @Autowired HoldExpiry holds;
    @Autowired TraceService tracing;
    @Autowired JdbcClient db;

    private long fullClass(String holder) {
        long id = db.sql("""
                        insert into class_session (title, trainer, starts_at, capacity)
                        values (?, 't', now() + interval '20 days', 1) returning id""")
                .param("Queue " + UUID.randomUUID()).query(Long.class).single();
        checkout.start(UUID.randomUUID().toString(), id, member(holder));
        return id;
    }

    private String member(String email) {
        db.sql("""
                insert into membership (id, member_email, amount_paise, status, valid_until)
                values (?, ?, 0, 'ACTIVE', now() + interval '1 day')""").params(UUID.randomUUID(), email).update();
        return email;
    }

    private static String someone() {
        return UUID.randomUUID() + "@example.com";
    }

    private String statusOf(long session, String email) {
        return db.sql("select status from booking where session_id = ? and member_email = ?")
                .params(session, email).query(String.class).optional().orElse("none");
    }

    private Booking bookingOf(long session, String email) {
        UUID id = db.sql("select id from booking where session_id = ? and member_email = ?")
                .params(session, email).query(UUID.class).single();
        return checkout.order(id, email);
    }

    @Test
    void aCancelledSeatGoesToTheFirstInTheQueueOnly() {
        String holder = someone();
        String first = member(someone());
        String second = member(someone());
        long session = fullClass(holder);
        assertThat(waitlist.join(session, first).position()).isEqualTo(1);
        assertThat(waitlist.join(session, second).position()).isEqualTo(2);

        checkout.cancel(bookingOf(session, holder).id(), holder);

        assertThat(statusOf(session, first)).isEqualTo("PENDING");
        assertThat(statusOf(session, second)).isEqualTo("none");
        assertThat(waitlist.places(second)).singleElement().extracting(Waitlist.Place::position).isEqualTo(1);
        assertThat(bookingOf(session, first).orderId()).isNotNull();
    }

    @Test
    void anUnpaidOfferPassesToTheNextPerson() {
        String holder = someone();
        String first = member(someone());
        String second = member(someone());
        long session = fullClass(holder);
        waitlist.join(session, first);
        waitlist.join(session, second);
        checkout.cancel(bookingOf(session, holder).id(), holder);

        db.sql("update booking set created_at = now() - interval '11 minutes' where member_email = ?")
                .param(first).update();
        holds.expireHolds();

        assertThat(statusOf(session, first)).isEqualTo("EXPIRED");
        assertThat(statusOf(session, second)).isEqualTo("PENDING");
    }

    @Test
    void anAddedSeatIsOfferedAndOnlyFullClassesHaveAQueue() {
        String holder = someone();
        String waiting = member(someone());
        long session = fullClass(holder);
        waitlist.join(session, waiting);

        schedule.setCapacity(session, 2);

        assertThat(statusOf(session, waiting)).isEqualTo("PENDING");
        schedule.setCapacity(session, 3);
        assertThrows(ApiException.class, () -> waitlist.join(session, member(someone())));
    }

    @Test
    void aTraceReachesTheEndOfTheOutboxAndLeavesNothingBehind() throws InterruptedException {
        var steps = tracing.trace();

        // The relay is switched off in tests, so only the steps before delivery can be seen.
        assertThat(steps).hasSize(5).extracting(TraceService.Step::done)
                .containsExactly(true, true, true, false, false);
        assertThat(db.sql("select count(*) from class_session where title = 'Trace demo'")
                .query(Integer.class).single()).isZero();
    }
}
