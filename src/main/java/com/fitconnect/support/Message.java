package com.fitconnect.support;

import java.time.OffsetDateTime;

/**
 * One line of a chat between a member and the front desk. It names the member, whoever wrote it.
 * Automatic means the AI wrote it for the desk, and screens must say so.
 */
public record Message(String id, long userId, String name, String email, boolean fromAdmin, String body,
                      OffsetDateTime sentAt, boolean automatic) {
}
