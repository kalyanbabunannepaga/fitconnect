package com.fitconnect.booking;

import java.util.UUID;

/** A booking with its payment. The order id is null until the payment provider has been asked for one. */
public record Booking(UUID id, long sessionId, String status, int amountPaise, String orderId) {
}
