package com.fitconnect.plan;

import java.time.LocalDate;
import java.util.Optional;

/**
 * One way to arrange a week of food. {@link MealService} asks each planner in {@code @Order} until one answers.
 * Planners are not told about health conditions; the service applies those rules to whatever comes back.
 */
public interface MealPlanner {

    /** How many days a menu covers. */
    int DAYS = 7;

    /**
     * Arranges a week, starting on the given day, with one dish for each time of day.
     *
     * @return empty if this planner cannot help right now, so the next one should try
     */
    Optional<WeekMenu> week(LocalDate start, Goal goal, Wellness.Food food);
}
