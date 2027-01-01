package com.fitconnect.membership;

import com.fitconnect.common.ApiException;
import com.fitconnect.events.Outbox;
import com.fitconnect.payment.PaymentGateway;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

/** Monthly membership. Only members with an active one can book classes. */
@Service
public class MembershipService {

    /** What a membership costs, in paise. */
    public static final int PRICE_PAISE = 99900;
    /** How long a paid membership lasts. */
    public static final int DAYS = 30;
    /** How long the free trial lasts. */
    public static final int TRIAL_DAYS = 7;

    /** What the membership page shows. The end date is null when there is no active membership. */
    public record Status(boolean active, OffsetDateTime validUntil, int pricePaise, int days,
                         boolean trialAvailable, int trialDays) {
    }

    /** A purchase that is waiting for payment. */
    public record Order(UUID id, String orderId, int amountPaise) {
    }

    /** A person with a running membership and when it ends. */
    public record Active(String email, OffsetDateTime validUntil) {
    }

    private final JdbcClient db;
    private final PaymentGateway gateway;
    private final Outbox outbox;
    private final TransactionTemplate transaction;

    public MembershipService(JdbcClient db, PaymentGateway gateway, Outbox outbox, TransactionTemplate transaction) {
        this.db = db;
        this.gateway = gateway;
        this.outbox = outbox;
        this.transaction = transaction;
    }

    /** Whether this person is a member now, and whether the free trial is still open to them. */
    public Status status(String email) {
        OffsetDateTime until = db.sql("""
                        select valid_until from membership
                        where member_email = ? and status = 'ACTIVE' and valid_until > now()
                        order by valid_until desc limit 1""")
                .param(email).query(OffsetDateTime.class).optional().orElse(null);
        boolean hadOne = db.sql("select count(*) from membership where member_email = ? and status = 'ACTIVE'")
                .param(email).query(Integer.class).single() > 0;
        return new Status(until != null, until, PRICE_PAISE, DAYS, !hadOne, TRIAL_DAYS);
    }

    /**
     * Guards everything that is only for members.
     *
     * @throws ApiException if there is no active membership
     */
    public void requireActive(String email) {
        if (!status(email).active()) {
            throw new ApiException(HttpStatus.PAYMENT_REQUIRED,
                    "This is a member feature. Start the free trial or get a membership.");
        }
    }

    /**
     * Starts the free trial.
     *
     * @throws ApiException if this person ever had a membership or trial
     */
    public Status startTrial(String email) {
        return transaction.execute(tx -> {
            UUID id = UUID.randomUUID();
            int started = db.sql("""
                            insert into membership (id, member_email, amount_paise, status, valid_until, trial)
                            select ?, ?, 0, 'ACTIVE', now() + make_interval(days => ?), true
                            where not exists (select 1 from membership where member_email = ? and status = 'ACTIVE')
                            on conflict do nothing""")
                    .params(id, email, TRIAL_DAYS, email).update();
            if (started == 0) {
                throw new ApiException(HttpStatus.CONFLICT, "The free trial is only for new members");
            }
            outbox.add("TRIAL_STARTED", id, email, "Your " + TRIAL_DAYS + "-day free trial has started");
            return status(email);
        });
    }

    /** People with a running membership and when it ends. */
    public List<Active> active() {
        return db.sql("""
                        select member_email as email, max(valid_until) as valid_until from membership
                        where status = 'ACTIVE' and valid_until > now() group by member_email""")
                .query(Active.class).list();
    }

    /** The admin gives free days, added after any time the member already has. */
    public void grant(String email) {
        transaction.executeWithoutResult(tx -> {
            UUID id = UUID.randomUUID();
            oneExtensionAtATime(email);
            db.sql("""
                            insert into membership (id, member_email, amount_paise, status, valid_until)
                            select cast(? as uuid), cast(? as text), 0, 'ACTIVE',
                            greatest(now(), coalesce(max(valid_until), now()))
                                + make_interval(days => ?)
                            from membership where member_email = ? and status = 'ACTIVE'""")
                    .params(id, email, DAYS, email).update();
            outbox.add("MEMBERSHIP_GRANTED", id, email, "The gym added " + DAYS + " days to your membership");
        });
    }

    /**
     * Ends the membership now, including renewals paid ahead. Classes already booked stay booked.
     * The rows stay ACTIVE with a past end date, so the free trial is not offered again.
     *
     * @throws ApiException if there is nothing to cancel
     */
    public Status cancel(String email) {
        return transaction.execute(tx -> {
            int ended = db.sql("""
                            update membership set valid_until = now()
                            where member_email = ? and status = 'ACTIVE' and valid_until > now()""")
                    .param(email).update();
            if (ended == 0) {
                throw new ApiException(HttpStatus.CONFLICT, "You have no active membership to cancel");
            }
            outbox.add("MEMBERSHIP_CANCELLED", UUID.randomUUID(), email, "Your membership was cancelled");
            return status(email);
        });
    }

    /** Starts a purchase. The provider is called outside any database transaction. */
    public Order start(String email) {
        db.sql("""
                        insert into membership (id, member_email, amount_paise, status) values (?, ?, ?, 'CREATED')
                        on conflict (member_email) where status = 'CREATED' do nothing""")
                .params(UUID.randomUUID(), email, PRICE_PAISE).update();
        Order order = unpaid(email);
        if (order.orderId() != null) {
            return order;
        }
        db.sql("update membership set order_id = ? where id = ? and order_id is null")
                .params(gateway.createOrder(order.amountPaise(), order.id().toString()), order.id()).update();
        return unpaid(email);
    }

    /**
     * One of the member's own purchases.
     *
     * @throws ApiException if it does not exist or belongs to someone else
     */
    public Order find(UUID id, String email) {
        return db.sql("select id, order_id, amount_paise from membership where id = ? and member_email = ?")
                .params(id, email).query(Order.class).optional()
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Purchase not found"));
    }

    /**
     * Activates a verified payment. Calling it twice adds the days only once.
     *
     * @throws ApiException if the signature does not match this purchase
     */
    public Status confirm(UUID id, String email, String paymentId, String signature) {
        Order order = find(id, email);
        if (order.orderId() == null || !gateway.verify(order.orderId(), paymentId, signature)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Payment could not be verified");
        }
        return transaction.execute(tx -> {
            // A renewal starts when the current membership ends.
            oneExtensionAtATime(email);
            int activated = db.sql("""
                            update membership set status = 'ACTIVE', gateway_payment_id = ?,
                            valid_until = greatest(now(), coalesce((select max(valid_until) from membership
                                where member_email = ? and status = 'ACTIVE'), now())) + make_interval(days => ?)
                            where id = ? and status = 'CREATED'""")
                    .params(paymentId, email, DAYS, id).update();
            if (activated == 1) {
                outbox.add("MEMBERSHIP_ACTIVATED", id, email, "Your membership is active for " + DAYS + " more days");
            }
            return status(email);
        });
    }

    // Both extensions read the current end date, so two at once would give the days of only one.
    private void oneExtensionAtATime(String email) {
        db.sql("select 1 from (select pg_advisory_xact_lock(hashtext(?))) locked")
                .param(email).query(Integer.class).single();
    }

    private Order unpaid(String email) {
        return db.sql("select id, order_id, amount_paise from membership where member_email = ? and status = 'CREATED'")
                .param(email).query(Order.class).single();
    }
}
