package com.fitconnect.plan;

import com.fitconnect.common.IndiaTime;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Suggests a week of food. {@link MealChoices} first finds the dishes that suit the member, and a planner then
 * arranges only those, so conditions and measurements never reach a planner or the language model.
 */
@Service
public class MealService {

    /**
     * The menu, why these dishes were chosen, and how to portion them.
     * The source is who arranged the dishes; the reasons and tips are always fixed rules.
     */
    public record Meals(String source, List<DayMenu> days, List<String> reasons, List<String> tips) {
    }

    private final List<MealPlanner> planners;

    public MealService(List<MealPlanner> planners) {
        this.planners = planners;
    }

    /** Seven days starting today. The body may be null when it is not known. */
    public Meals suggest(Goal goal, Wellness.Food food, Wellness.Body body, Set<Wellness.Condition> conditions) {
        Map<Dish.Time, List<Dish>> choices = MealChoices.of(goal, food, body, conditions);
        WeekMenu menu = planners.stream()
                .map(planner -> planner.week(IndiaTime.today(), choices))
                .flatMap(Optional::stream)
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("No meal planner had an answer"));
        return new Meals(menu.source(), menu.days(), MealChoices.reasons(goal, body, conditions),
                Wellness.foodTips(goal, body, conditions));
    }
}
