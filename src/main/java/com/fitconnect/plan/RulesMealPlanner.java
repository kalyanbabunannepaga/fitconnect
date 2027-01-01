package com.fitconnect.plan;

import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.IntStream;

/** Arranges meals by fixed rules. It always has an answer, so it comes last. */
@Component
@Order(2)
public class RulesMealPlanner implements MealPlanner {

    /** Shares no factor with the seven days, so a week uses seven different dishes and similar ones are spread out. */
    private static final int STEP = 3;

    @Override
    public Optional<WeekMenu> week(LocalDate start, Map<Dish.Time, List<Dish>> choices) {
        List<DayMenu> days = IntStream.range(0, DAYS).mapToObj(start::plusDays)
                .map(date -> new DayMenu(date, Arrays.stream(Dish.Time.values())
                        .map(time -> turn(choices.get(time), date)).toList()))
                .toList();
        return Optional.of(new WeekMenu("rules", days));
    }

    private static Dish turn(List<Dish> dishes, LocalDate date) {
        return dishes.get(Math.floorMod(date.toEpochDay() * STEP, Math.min(DAYS, dishes.size())));
    }
}
