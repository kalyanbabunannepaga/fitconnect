package com.fitconnect.plan;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Picks the dishes that suit one member, from their goal, food, BMI and health conditions. Planners only ever see
 * the finished list, so the reasons behind it stay here. General guidance only, not medical advice.
 */
public final class MealChoices {

    /** Enough choice for a varied week, and short enough for the language model's free limit of tokens a minute. */
    public static final int PER_MEAL = 9;

    private MealChoices() {
    }

    /** The best dishes for each time of day, most suitable first. The body may be null when it is not known. */
    public static Map<Dish.Time, List<Dish>> of(Goal goal, Wellness.Food food, Wellness.Body body,
                                                Set<Wellness.Condition> conditions) {
        List<Dish.Style> styles = styles(goal, body);
        Set<Dish.Tag> avoided = avoided(conditions);
        Map<Dish.Time, List<Dish>> choices = new EnumMap<>(Dish.Time.class);
        for (Dish.Time time : Dish.Time.values()) {
            choices.put(time, DishList.ALL.stream()
                    .filter(dish -> dish.time() == time && dish.fits(food))
                    .filter(dish -> dish.tags().stream().noneMatch(avoided::contains))
                    .sorted(Comparator.<Dish>comparingInt(dish -> styles.indexOf(dish.style()))
                            .thenComparing(Dish::kind, Comparator.reverseOrder()))
                    .limit(PER_MEAL)
                    .toList());
        }
        return choices;
    }

    /** Says in plain words how the member's answers changed the dishes, so the page can show it. */
    public static List<String> reasons(Goal goal, Wellness.Body body, Set<Wellness.Condition> conditions) {
        List<String> reasons = new ArrayList<>();
        if (Wellness.underweight(body)) {
            reasons.add("Your BMI is below the healthy range, so filling, high-protein dishes come first.");
        } else if (Wellness.overweight(body)) {
            reasons.add(goal == Goal.STRENGTH
                    ? "High-protein dishes come first for strength, then lighter ones because of your BMI."
                    : "Your BMI is above the healthy range, so lighter dishes come first.");
        } else {
            reasons.add("The dishes that suit your goal best come first.");
        }
        if (conditions.contains(Wellness.Condition.DIABETES)) {
            reasons.add("Diabetes: no sweet dishes, and none based on rice, idli or poha.");
        }
        if (conditions.contains(Wellness.Condition.HIGH_BP) || conditions.contains(Wellness.Condition.HEART)) {
            reasons.add("High BP or heart condition: no rich paneer, bhurji or curry dishes.");
        }
        if (conditions.contains(Wellness.Condition.THYROID)) {
            reasons.add("Thyroid: no soya or tofu dishes.");
        }
        if (conditions.contains(Wellness.Condition.ASTHMA) || conditions.contains(Wellness.Condition.KNEE_PAIN)
                || conditions.contains(Wellness.Condition.BACK_PAIN)) {
            reasons.add("Asthma, knee pain and back pain change your classes, not your food.");
        }
        return reasons;
    }

    /** All styles, best first. Body type counts before the goal, except that strength always needs protein. */
    private static List<Dish.Style> styles(Goal goal, Wellness.Body body) {
        if (Wellness.underweight(body)) {
            return List.of(Dish.Style.PROTEIN, Dish.Style.BALANCED, Dish.Style.LIGHT);
        }
        if (Wellness.overweight(body)) {
            return goal == Goal.STRENGTH
                    ? List.of(Dish.Style.PROTEIN, Dish.Style.LIGHT, Dish.Style.BALANCED)
                    : List.of(Dish.Style.LIGHT, Dish.Style.PROTEIN, Dish.Style.BALANCED);
        }
        return switch (goal) {
            case STRENGTH -> List.of(Dish.Style.PROTEIN, Dish.Style.BALANCED, Dish.Style.LIGHT);
            case FAT_LOSS -> List.of(Dish.Style.LIGHT, Dish.Style.PROTEIN, Dish.Style.BALANCED);
            case FLEXIBILITY -> List.of(Dish.Style.BALANCED, Dish.Style.LIGHT, Dish.Style.PROTEIN);
            case GENERAL -> List.of(Dish.Style.BALANCED, Dish.Style.PROTEIN, Dish.Style.LIGHT);
        };
    }

    private static Set<Dish.Tag> avoided(Set<Wellness.Condition> conditions) {
        Set<Dish.Tag> tags = EnumSet.noneOf(Dish.Tag.class);
        conditions.stream().map(MealChoices::avoided).flatMap(Collection::stream).forEach(tags::add);
        return tags;
    }

    private static List<Dish.Tag> avoided(Wellness.Condition condition) {
        return switch (condition) {
            case DIABETES -> List.of(Dish.Tag.SWEET, Dish.Tag.RICE);
            case HIGH_BP, HEART -> List.of(Dish.Tag.RICH);
            case THYROID -> List.of(Dish.Tag.SOY);
            case ASTHMA, KNEE_PAIN, BACK_PAIN -> List.of();
        };
    }
}
