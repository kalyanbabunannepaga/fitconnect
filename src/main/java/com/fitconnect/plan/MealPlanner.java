package com.fitconnect.plan;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * One way to arrange a week of food. {@link MealService} asks each planner in {@code @Order} until one answers.
 * The choices already suit the member, so planners are not told about measurements or health conditions.
 */
public interface MealPlanner {

    /** How many days a menu covers. */
    int DAYS = 7;

    /**
     * Arranges a week, starting on the given day, with one dish for each time of day.
     *
     * @param choices the only dishes that may be used, best first, with at least one for each time of day
     * @return empty if this planner cannot help right now, so the next one should try
     */
    Optional<WeekMenu> week(LocalDate start, Map<Dish.Time, List<Dish>> choices);
}
