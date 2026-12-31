package com.fitconnect.live;

/**
 * Published when something new was stored for a member: a notification, or a message with the front desk.
 * It carries no content. Whoever is told reads it through the usual endpoints, which check access.
 */
public record InboxChanged(String email) {
}
