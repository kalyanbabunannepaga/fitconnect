package com.fitconnect;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fitconnect.llm.LlmClient;
import com.fitconnect.plan.AiMealPlanner;
import com.fitconnect.plan.DayMenu;
import com.fitconnect.plan.Dish;
import com.fitconnect.plan.DishList;
import com.fitconnect.plan.Goal;
import com.fitconnect.plan.MealChoices;
import com.fitconnect.plan.MealService;
import com.fitconnect.plan.RulesMealPlanner;
import com.fitconnect.plan.Wellness;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.Collections;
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

    private static final Wellness.Body THIN = Wellness.body(175, 50);
    private static final Wellness.Body HEALTHY = Wellness.body(175, 65);
    private static final Wellness.Body HEAVY = Wellness.body(175, 90);
    private final RulesMealPlanner rules = new RulesMealPlanner();
    private final LlmClient model = mock(LlmClient.class);
    private final MealService service = new MealService(List.of(new AiMealPlanner(model, rules), rules));

    @Test
    void everyMemberGetsSevenDifferentDishesForEachMeal() {
        for (Wellness.Food food : Wellness.Food.values()) {
            for (Goal goal : Goal.values()) {
                // Every condition at once is the shortest list anyone can get.
                for (Set<Wellness.Condition> conditions : List.of(Set.<Wellness.Condition>of(),
                        Set.of(Wellness.Condition.values()))) {
                    List<Dish> dishes = week(goal, food, null, conditions);
                    assertEquals(28, dishes.stream().distinct().count(), goal + " " + food + conditions);
                    assertTrue(dishes.stream().allMatch(dish -> dish.fits(food)), goal + " " + food);
                }
            }
        }
    }

    @Test
    void goalFoodAndBodyTypeEachChangeTheMenu() {
        List<Dish> healthy = week(Goal.GENERAL, Wellness.Food.EGG, HEALTHY, Set.of());
        List<Dish> heavy = week(Goal.GENERAL, Wellness.Food.EGG, HEAVY, Set.of());
        List<Dish> thin = week(Goal.GENERAL, Wellness.Food.EGG, THIN, Set.of());

        assertNotEquals(healthy, week(Goal.STRENGTH, Wellness.Food.EGG, HEALTHY, Set.of()));
        assertNotEquals(healthy, week(Goal.GENERAL, Wellness.Food.VEG, HEALTHY, Set.of()));
        assertNotEquals(healthy, heavy);
        assertNotEquals(healthy, thin);
        assertTrue(count(heavy, Dish.Style.LIGHT) > count(healthy, Dish.Style.LIGHT));
        assertTrue(count(thin, Dish.Style.PROTEIN) > count(healthy, Dish.Style.PROTEIN));
    }

    @Test
    void healthConditionsLeaveOutDishes() {
        assertLeftOut(Wellness.Condition.DIABETES, Dish.Tag.SWEET, Dish.Tag.RICE);
        assertLeftOut(Wellness.Condition.HIGH_BP, Dish.Tag.RICH);
        assertLeftOut(Wellness.Condition.HEART, Dish.Tag.RICH);
        assertLeftOut(Wellness.Condition.THYROID, Dish.Tag.SOY);
    }

    @Test
    void theMemberIsToldWhyTheseDishesWereChosen() {
        String reasons = String.join(" ", service.suggest(Goal.GENERAL, Wellness.Food.EGG, HEAVY,
                Set.of(Wellness.Condition.DIABETES, Wellness.Condition.KNEE_PAIN)).reasons());
        assertTrue(reasons.contains("lighter dishes") && reasons.contains("Diabetes") && reasons.contains("knee pain"));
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
        for (String secret : List.of("diabetes", "thyroid", "bmi", "27.7", "overweight")) {
            assertFalse(sent.contains(secret), secret);
        }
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
        return MealChoices.of(Goal.GENERAL, Wellness.Food.VEG, null, Set.of()).get(time).get(day).id();
    }

    /** A week from the rules, because the model is not configured in these tests. */
    private List<Dish> week(Goal goal, Wellness.Food food, Wellness.Body body, Set<Wellness.Condition> conditions) {
        return dishes(service.suggest(goal, food, body, conditions).days());
    }

    private void assertLeftOut(Wellness.Condition condition, Dish.Tag... tags) {
        for (Wellness.Food food : Wellness.Food.values()) {
            for (Goal goal : Goal.values()) {
                assertTrue(MealChoices.of(goal, food, HEALTHY, Set.of(condition)).values().stream()
                        .flatMap(List::stream).allMatch(dish -> Collections.disjoint(dish.tags(), List.of(tags))));
            }
        }
    }

    private static long count(List<Dish> dishes, Dish.Style style) {
        return dishes.stream().filter(dish -> dish.style() == style).count();
    }

    private static List<Dish> dishes(List<DayMenu> days) {
        return days.stream().flatMap(day -> day.dishes().stream()).toList();
    }
}
