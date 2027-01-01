package com.fitconnect.plan;

import java.util.List;

/** A week of food. The source is "ai" or "rules", so the page can say who arranged it. */
public record WeekMenu(String source, List<DayMenu> days) {
}
