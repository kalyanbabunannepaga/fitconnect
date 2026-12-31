package com.fitconnect.payment;

/** The booking code depends on this interface only, so a new provider needs no change there. */
public interface PaymentGateway {
    /** Which provider this is. The page uses it to choose the payment window. */
    String name();

    /** The key the browser may know, or an empty string if there is none. */
    String publicKey();

    /** Opens an order for this amount and returns its id. Nothing is charged yet. */
    String createOrder(int amountPaise, String receipt);

    /** Whether the provider really approved this payment for this order. The browser's word is not enough. */
    boolean verify(String orderId, String paymentId, String signature);

    /** Sends the money back. An exception means it was not refunded. */
    void refund(String paymentId, int amountPaise);
}
