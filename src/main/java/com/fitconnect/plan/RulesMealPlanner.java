package com.fitconnect.plan;

import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.stream.IntStream;

/** Arranges meals by fixed rules. It always has an answer, so it comes last. */
@Component
@Order(2)
public class RulesMealPlanner implements MealPlanner {

    /** Shares no factor with the seven days, so a week uses seven different dishes and similar ones are spread out. */
    private static final int STEP = 3;

    @Override
    public Optional<WeekMenu> week(LocalDate start, Goal goal, Wellness.Food food) {
        List<List<Dish>> best = Arrays.stream(Dish.Time.values())
                .map(time -> DishList.best(time, goal, food, DAYS)).toList();
        List<DayMenu> days = IntStream.range(0, DAYS).mapToObj(start::plusDays)
                .map(date -> new DayMenu(date, best.stream()
                        .map(dishes -> dishes.get(Math.floorMod(date.toEpochDay() * STEP, dishes.size())))
                        .toList()))
                .toList();
        return Optional.of(new WeekMenu("rules", days));
    }
}
