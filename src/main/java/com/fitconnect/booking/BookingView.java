package com.fitconnect.booking;

import java.time.OffsetDateTime;
import java.util.UUID;

/** A booking together with its class, as My bookings shows it. An unpaid one says when its seat is let go. */
public record BookingView(UUID id, long sessionId, String status, String title, String trainer,
                          OffsetDateTime startsAt, int amountPaise, String orderId,
                          OffsetDateTime payBy) {
}
