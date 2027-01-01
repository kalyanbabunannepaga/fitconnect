package com.fitconnect.plan;

import com.fasterxml.jackson.databind.JsonNode;
import com.fitconnect.llm.LlmClient;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Lets the language model arrange the week. It only sees the goal and the dishes the member can eat, never
 * measurements or health conditions. It picks by id, so it cannot add a dish of its own, and gaps are filled by rules.
 */
@Component
@Order(1)
public class AiMealPlanner implements MealPlanner {

    private static final Logger log = LoggerFactory.getLogger(AiMealPlanner.class);
    /** The same dish at most this often in a week. */
    private static final int REPEATS = 2;
    /** Enough choice for a varied week, and short enough for the free limit of tokens per minute. */
    private static final int CHOICES = 9;

    private static final String SYSTEM = """
            You arrange a 7-day menu for a gym member in India. Use only dish ids from the list, each under its own
            time of day. The best dishes for the goal come first in each line. Use as many different dishes as you
            can, and avoid the same main ingredient at lunch and dinner of one day.
            Answer as JSON with exactly 7 days:
            {"days": [{"breakfast": 1, "lunch": 2, "snack": 3, "dinner": 4}]}.""";

    private final LlmClient model;
    private final RulesMealPlanner rules;

    public AiMealPlanner(LlmClient model, RulesMealPlanner rules) {
        this.model = model;
        this.rules = rules;
    }

    @Override
    public Optional<WeekMenu> week(LocalDate start, Goal goal, Wellness.Food food) {
        if (!model.configured()) {
            return Optional.empty();
        }
        try {
            Map<Dish.Time, List<Dish>> choices = new EnumMap<>(Dish.Time.class);
            for (Dish.Time time : Dish.Time.values()) {
                choices.put(time, DishList.best(time, goal, food, CHOICES));
            }
            List<Dish> allowed = choices.values().stream().flatMap(List::stream).toList();
            String list = choices.entrySet().stream().map(AiMealPlanner::line).collect(Collectors.joining("\n"));
            JsonNode days = model.askJson(SYSTEM, "Goal: " + goal + ". Eats: " + food + ".\n" + list).path("days");
            return checked(days, allowed, rules.week(start, goal, food).orElseThrow());
        } catch (IOException | RuntimeException e) {
            log.warn("Language model call failed, so another meal planner is used", e);
            return Optional.empty();
        }
    }

    private static String line(Map.Entry<Dish.Time, List<Dish>> choice) {
        return choice.getKey() + ": " + choice.getValue().stream()
                .map(dish -> dish.id() + " " + dish.name()).collect(Collectors.joining("; "));
    }

    /** Keeps real dishes at the right time of day. Empty when less than half the week is usable. */
    private static Optional<WeekMenu> checked(JsonNode answer, List<Dish> allowed, WeekMenu fallback) {
        Map<Integer, Dish> byId = allowed.stream().collect(Collectors.toMap(Dish::id, Function.identity()));
        Map<Integer, Integer> used = new HashMap<>();
        List<DayMenu> days = new ArrayList<>();
        int kept = 0;
        for (int day = 0; day < DAYS; day++) {
            List<Dish> dishes = new ArrayList<>();
            for (Dish standIn : fallback.days().get(day).dishes()) {
                String time = standIn.time().name().toLowerCase(Locale.ROOT);
                Dish pick = byId.get(answer.path(day).path(time).asInt());
                boolean good = pick != null && pick.time() == standIn.time()
                        && used.merge(pick.id(), 1, Integer::sum) <= REPEATS;
                dishes.add(good ? pick : standIn);
                kept += good ? 1 : 0;
            }
            days.add(new DayMenu(fallback.days().get(day).date(), dishes));
        }
        boolean usable = kept * 2 >= DAYS * Dish.Time.values().length;
        return usable ? Optional.of(new WeekMenu("ai", days)) : Optional.empty();
    }
}
