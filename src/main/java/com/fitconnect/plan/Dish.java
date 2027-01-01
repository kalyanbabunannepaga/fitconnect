package com.fitconnect.plan;

import java.util.Set;

/**
 * One dish the gym is happy to suggest. Every menu is built from {@link DishList}, so nothing else can appear on it.
 *
 * @param kind  what someone has to eat to have it; a vegetarian never gets an egg or meat dish
 * @param style which goals and body types it suits best
 * @param tags  what a health condition may rule out
 */
public record Dish(int id, Time time, String name, Wellness.Food kind, Style style, Set<Tag> tags) {

    /** When it is eaten, in the order of the day. */
    public enum Time { BREAKFAST, LUNCH, SNACK, DINNER }

    /** High in protein, light, or in between. */
    public enum Style { PROTEIN, LIGHT, BALANCED }

    /** Sweet or sugary, mostly rice, rich in fat, or made from soya. */
    public enum Tag { SWEET, RICE, RICH, SOY }

    /** Whether someone who eats this way can have it. People who eat meat also eat eggs and vegetarian food. */
    public boolean fits(Wellness.Food food) {
        return kind.compareTo(food) <= 0;
    }
}
