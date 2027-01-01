package com.fitconnect.plan;

import java.time.LocalDate;
import java.util.List;

/** One day of a menu, with its dishes in the order of the day. */
public record DayMenu(LocalDate date, List<Dish> dishes) {
}
