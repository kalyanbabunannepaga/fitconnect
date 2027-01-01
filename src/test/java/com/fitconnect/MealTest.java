package com.fitconnect;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fitconnect.llm.LlmClient;
import com.fitconnect.plan.AiMealPlanner;
import com.fitconnect.plan.DayMenu;
import com.fitconnect.plan.Dish;
import com.fitconnect.plan.DishList;
import com.fitconnect.plan.Goal;
import com.fitconnect.plan.MealService;
import com.fitconnect.plan.RulesMealPlanner;
import com.fitconnect.plan.WeekMenu;
import com.fitconnect.plan.Wellness;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.function.IntFunction;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** A week of food: varied, right for the member, and safe whatever the language model answers. */
class MealTest {

    private static final LocalDate START = LocalDate.of(2027, 1, 1);
    private final RulesMealPlanner rules = new RulesMealPlanner();
    private final LlmClient model = mock(LlmClient.class);
    private final MealService service = new MealService(List.of(new AiMealPlanner(model, rules), rules));

    @Test
    void everyWeekIsVariedAndFitsWhatTheMemberEats() {
        for (Wellness.Food food : Wellness.Food.values()) {
            for (Goal goal : Goal.values()) {
                List<Dish> dishes = dishes(rules.week(START, goal, food).orElseThrow().days());
                assertEquals(28, dishes.stream().distinct().count(), goal + " " + food);
                assertTrue(dishes.stream().allMatch(dish -> dish.fits(food)), goal + " " + food);
            }
        }
    }

    @Test
    void goalAndFoodChangeTheMenu() {
        WeekMenu strength = rules.week(START, Goal.STRENGTH, Wellness.Food.VEG).orElseThrow();
        assertNotEquals(strength, rules.week(START, Goal.FAT_LOSS, Wellness.Food.VEG).orElseThrow());
        assertNotEquals(strength, rules.week(START, Goal.STRENGTH, Wellness.Food.EGG).orElseThrow());
        assertNotEquals(rules.week(START, Goal.STRENGTH, Wellness.Food.EGG),
                rules.week(START, Goal.STRENGTH, Wellness.Food.NON_VEG));
    }

    @Test
    void noSweetDishForDiabetes() {
        for (Goal goal : Goal.values()) {
            for (Wellness.Food food : Wellness.Food.values()) {
                assertFalse(dishes(service.suggest(goal, food, null, Set.of(Wellness.Condition.DIABETES)).days())
                        .stream().anyMatch(Dish::sweet), goal + " " + food);
            }
        }
    }

    @Test
    void wrongPicksFromTheModelAreReplaced() throws Exception {
        int meat = DishList.ALL.stream().filter(dish -> dish.kind() == Wellness.Food.NON_VEG
                && dish.time() == Dish.Time.DINNER).findFirst().orElseThrow().id();
        answer(day -> "{\"breakfast\":%d,\"lunch\":%d,\"snack\":%d,\"dinner\":%d}"
                .formatted(veg(Dish.Time.BREAKFAST, day), veg(Dish.Time.LUNCH, day), veg(Dish.Time.LUNCH, day), meat));

        MealService.Meals meals = service.suggest(Goal.GENERAL, Wellness.Food.VEG, null, Set.of());

        assertEquals("ai", meals.source());
        for (DayMenu day : meals.days()) {
            assertEquals(List.of(Dish.Time.values()), day.dishes().stream().map(Dish::time).toList());
            assertTrue(day.dishes().stream().allMatch(dish -> dish.fits(Wellness.Food.VEG)));
        }
    }

    @Test
    void rulesTakeOverWhenTheAnswerIsMostlyUnusable() throws Exception {
        answer(day -> "{\"breakfast\":9999}");
        assertEquals("rules", service.suggest(Goal.GENERAL, Wellness.Food.VEG, null, Set.of()).source());
    }

    @Test
    void theModelNeverSeesHealthDetails() throws Exception {
        answer(day -> "{}");
        service.suggest(Goal.GENERAL, Wellness.Food.VEG, Wellness.body(170, 80),
                Set.of(Wellness.Condition.DIABETES, Wellness.Condition.THYROID));

        ArgumentCaptor<String> question = ArgumentCaptor.forClass(String.class);
        verify(model).askJson(any(), question.capture());
        String sent = question.getValue().toLowerCase();
        assertFalse(sent.contains("diabetes") || sent.contains("thyroid") || sent.contains("bmi"));
        // Sweet dishes are still listed, so the list itself gives nothing away.
        assertTrue(sent.contains("guava"));
    }

    private void answer(IntFunction<String> day) throws Exception {
        StringBuilder days = new StringBuilder(day.apply(0));
        for (int i = 1; i < 7; i++) {
            days.append(',').append(day.apply(i));
        }
        JsonNode json = new ObjectMapper().readTree("{\"days\":[" + days + "]}");
        when(model.configured()).thenReturn(true);
        when(model.askJson(any(), any())).thenReturn(json);
    }

    private static int veg(Dish.Time time, int day) {
        return DishList.forFood(Wellness.Food.VEG).stream().filter(dish -> dish.time() == time).toList().get(day).id();
    }

    private static List<Dish> dishes(List<DayMenu> days) {
        return days.stream().flatMap(day -> day.dishes().stream()).toList();
    }
}
