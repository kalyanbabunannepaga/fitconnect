package com.fitconnect.plan;

import com.fitconnect.booking.ClassSession;

import java.util.List;
import java.util.Optional;

/** One way to choose a week of classes. {@link PlanService} asks each planner in {@code @Order} until one answers. */
public interface ClassPlanner {

    /**
     * Chooses classes for a goal.
     *
     * @param open the only classes that may be chosen; never empty
     * @param days how many days to fill, with at most one class a day
     * @return empty if this planner cannot help right now, so the next one should try
     */
    Optional<PlannedClasses> plan(List<ClassSession> open, Goal goal, int days);
}
