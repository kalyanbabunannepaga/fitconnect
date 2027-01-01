package com.fitconnect.assistant;

/**
 * A change the assistant proposes to the admin. The server does not carry it out: the admin's browser calls the
 * same address as the button on the admin page, so that address checks who is asking and what is allowed.
 * Only the fields the type needs are set.
 */
public record AdminAction(String type, Long slotId, Integer capacity, String title, String trainer,
                          String startsAt, String member) {
}
