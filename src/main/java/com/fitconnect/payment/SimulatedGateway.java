package com.fitconnect.payment;

import org.springframework.stereotype.Component;

import java.util.UUID;

/** Stands in for a real provider until Razorpay test keys are set. No money moves. */
@Component
@ConditionalOnSimulation
public class SimulatedGateway implements PaymentGateway {

    private final String secret = UUID.randomUUID().toString();

    @Override
    public String name() {
        return "simulated";
    }

    @Override
    public String publicKey() {
        return "";
    }

    @Override
    public String createOrder(int amountPaise, String receipt) {
        return "sim_order_" + UUID.randomUUID();
    }

    /** Proof of a payment, in the form a provider gives it to the browser. */
    public record Approval(String paymentId, String signature) {
    }

    /** What a real checkout window would hand back after the customer pays. */
    public Approval approve(String orderId) {
        String paymentId = "sim_pay_" + UUID.randomUUID();
        return new Approval(paymentId, Hmac.sign(secret, orderId + "|" + paymentId));
    }

    @Override
    public boolean verify(String orderId, String paymentId, String signature) {
        return Hmac.matches(Hmac.sign(secret, orderId + "|" + paymentId), signature);
    }

    @Override
    public void refund(String paymentId, int amountPaise) {
        // nothing to return
    }
}
