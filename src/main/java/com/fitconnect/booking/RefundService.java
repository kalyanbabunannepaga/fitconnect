package com.fitconnect.booking;

import com.fitconnect.payment.PaymentGateway;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.UUID;

/**
 * Sends money back for cancelled bookings, and keeps trying until the provider accepts.
 * No database transaction is open while waiting for the provider.
 */
@Service
public class RefundService {

    private static final Logger log = LoggerFactory.getLogger(RefundService.class);

    private final JdbcClient db;
    private final PaymentGateway gateway;

    RefundService(JdbcClient db, PaymentGateway gateway) {
        this.db = db;
        this.gateway = gateway;
    }

    record Due(UUID bookingId, String gatewayPaymentId, int amountPaise) {
    }

    /** Tries one refund. A failure is logged and left as REFUND_PENDING for the retry; nothing is thrown. */
    public void refund(UUID bookingId, String paymentId, int amountPaise) {
        try {
            gateway.refund(paymentId, amountPaise);
            db.sql("update payment set status = 'REFUNDED' where booking_id = ?").param(bookingId).update();
        } catch (RuntimeException e) {
            log.warn("Refund failed for booking {}, will be tried again", bookingId, e);
        }
    }

    /** Tries overdue refunds again. Each is claimed for five minutes first, so two runs cannot both send it. */
    @Scheduled(fixedDelay = 60_000)
    public void retry() {
        List<Due> due = db.sql("""
                        update payment set refund_after = now() + interval '5 minutes'
                        where id in (select id from payment
                                     where status = 'REFUND_PENDING' and (refund_after is null or refund_after <= now())
                                     limit 20 for update skip locked)
                        returning booking_id, gateway_payment_id, amount_paise""")
                .query(Due.class).list();
        due.forEach(refund -> refund(refund.bookingId(), refund.gatewayPaymentId(), refund.amountPaise()));
    }
}
