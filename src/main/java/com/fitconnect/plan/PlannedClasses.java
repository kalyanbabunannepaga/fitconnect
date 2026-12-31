package com.fitconnect.plan;

import com.fitconnect.booking.ClassSession;

import java.util.List;

/** The classes of a suggested week. The source is "ai" or "rules", so the page can say who chose them. */
public record PlannedClasses(String source, String summary, List<Item> items) {

    /** One class and why it was chosen. */
    public record Item(ClassSession session, String reason) {
    }
}
