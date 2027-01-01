package com.fitconnect.plan;

import com.fitconnect.common.IndiaTime;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Suggests a week of food. A planner arranges the dishes; the health rules are applied here afterwards, so
 * conditions and measurements never reach a planner or the language model.
 */
@Service
public class MealService {

    /** The menu and how to portion it. The source is who arranged the dishes; the tips are always fixed rules. */
    public record Meals(String source, List<DayMenu> days, List<String> tips) {
    }

    private final List<MealPlanner> planners;

    public MealService(List<MealPlanner> planners) {
        this.planners = planners;
    }

    /** Seven days starting today. The body may be null when it is not known. */
    public Meals suggest(Goal goal, Wellness.Food food, Wellness.Body body, Set<Wellness.Condition> conditions) {
        WeekMenu menu = planners.stream()
                .map(planner -> planner.week(IndiaTime.today(), goal, food))
                .flatMap(Optional::stream)
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("No meal planner had an answer"));
        List<DayMenu> days = conditions.contains(Wellness.Condition.DIABETES)
                ? withoutSweets(menu.days(), goal, food) : menu.days();
        return new Meals(menu.source(), days, Wellness.foodTips(goal, body, conditions));
    }

    /** Swaps each sweet dish for another at the same time of day, taking turns so the week stays varied. */
    private static List<DayMenu> withoutSweets(List<DayMenu> days, Goal goal, Wellness.Food food) {
        List<DayMenu> safe = new ArrayList<>();
        int turn = 0;
        for (DayMenu day : days) {
            List<Dish> dishes = new ArrayList<>();
            for (Dish dish : day.dishes()) {
                dishes.add(dish.sweet() ? standIn(dish.time(), goal, food, turn++) : dish);
            }
            safe.add(new DayMenu(day.date(), dishes));
        }
        return safe;
    }

    private static Dish standIn(Dish.Time time, Goal goal, Wellness.Food food, int turn) {
        List<Dish> choices = DishList.forFood(food).stream()
                .filter(dish -> dish.time() == time && !dish.sweet() && dish.suits(goal))
                .toList();
        return choices.get(turn % choices.size());
    }
}
