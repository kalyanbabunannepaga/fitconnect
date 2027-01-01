package com.fitconnect.plan;

/**
 * One dish the gym is happy to suggest. Every menu is built from {@link DishList}, so nothing else can appear on it.
 *
 * @param kind  what someone has to eat to have it; a vegetarian never gets an egg or meat dish
 * @param style which goals it suits best
 * @param sweet true for fruit and other sweet food, which is swapped for a member with diabetes
 */
public record Dish(int id, Time time, String name, Wellness.Food kind, Style style, boolean sweet) {

    /** When it is eaten, in the order of the day. */
    public enum Time { BREAKFAST, LUNCH, SNACK, DINNER }

    /** High in protein, light, or in between. */
    public enum Style { PROTEIN, LIGHT, BALANCED }

    /** Whether someone who eats this way can have it. People who eat meat also eat eggs and vegetarian food. */
    public boolean fits(Wellness.Food food) {
        return kind.compareTo(food) <= 0;
    }

    /** Whether it is the best style for the goal. */
    public boolean suits(Goal goal) {
        return style == switch (goal) {
            case STRENGTH -> Style.PROTEIN;
            case FAT_LOSS -> Style.LIGHT;
            case FLEXIBILITY, GENERAL -> Style.BALANCED;
        };
    }
}
