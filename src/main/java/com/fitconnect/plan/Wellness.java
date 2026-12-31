package com.fitconnect.plan;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * Fixed rules for BMI, health conditions and meal ideas. General guidance only, not medical advice.
 * These details are used for one answer: they are not saved and not sent to the language model.
 */
public final class Wellness {

    /** What a member eats. */
    public enum Food { VEG, EGG, NON_VEG }

    /** Health conditions that change which classes and meals are suggested. */
    public enum Condition { DIABETES, HIGH_BP, HEART, ASTHMA, KNEE_PAIN, BACK_PAIN, THYROID }

    /** Body mass index and the band it falls in. */
    public record Body(double bmi, String band) {
    }

    /** One meal idea. */
    public record Meal(String when, String food) {
    }

    private Wellness() {
    }

    /** Bands follow the cut-offs commonly used for Indian adults. Null when height or weight is missing. */
    public static Body body(Integer heightCm, Integer weightKg) {
        if (heightCm == null || weightKg == null) {
            return null;
        }
        double metres = heightCm / 100.0;
        double bmi = Math.round(weightKg / (metres * metres) * 10) / 10.0;
        String band = bmi < 18.5 ? "Underweight" : bmi < 23 ? "Healthy range" : bmi < 25 ? "Overweight" : "Obese range";
        return new Body(bmi, band);
    }

    /** Fat loss is not planned for someone who is already underweight. */
    public static Goal safeGoal(Goal goal, Body body) {
        return goal == Goal.FAT_LOSS && body != null && body.bmi() < 18.5
                ? Goal.GENERAL : goal;
    }

    /** Whether a class is left out because of a condition. */
    public static boolean avoids(Set<Condition> conditions, String title) {
        if (title.contains("HIIT")) {
            return conditions.stream().anyMatch(c -> c != Condition.DIABETES && c != Condition.THYROID);
        }
        if (title.contains("Strength")) {
            return conditions.contains(Condition.HEART) || conditions.contains(Condition.BACK_PAIN);
        }
        return title.contains("Spin") && conditions.contains(Condition.HEART);
    }

    /** Safety advice for the page, starting with why the goal was changed, if it was. */
    public static List<String> notes(Set<Condition> conditions, Goal asked, Body body) {
        List<String> notes = new ArrayList<>();
        if (asked != safeGoal(asked, body)) {
            notes.add("Your BMI is below the healthy range, so this is a stay-fit plan, not a fat-loss one.");
        }
        if (!conditions.isEmpty()) {
            notes.add("Check with your doctor before you start, and tell your coach about your condition.");
        }
        if (conditions.contains(Condition.HEART) || conditions.contains(Condition.HIGH_BP)) {
            notes.add("Stop and get help if you feel chest pain, dizziness or unusual breathlessness.");
        }
        if (conditions.contains(Condition.ASTHMA)) {
            notes.add("Keep your prescribed inhaler with you in class.");
        }
        if (conditions.contains(Condition.DIABETES)) {
            notes.add("Do not skip meals around class, and follow your doctor's advice on sugar levels.");
        }
        return notes;
    }

    /** A day of simple meal ideas for the goal, followed by what to go easy on. */
    public static List<Meal> meals(Goal goal, Food food, Set<Condition> conditions) {
        String protein = switch (food) {
            case VEG -> "paneer, dal or curd";
            case EGG -> "eggs, dal or curd";
            case NON_VEG -> "chicken, fish or eggs";
        };
        boolean lessSugar = conditions.contains(Condition.DIABETES);
        String breakfast = food == Food.VEG
                ? "Idli or vegetable poha with a bowl of curd" : "Two eggs with whole-wheat toast or idli";
        String lunch = switch (goal) {
            case STRENGTH -> "Rice or roti with a large serving of " + protein + " and vegetables";
            case FAT_LOSS -> "Half a plate of vegetables, a serving of " + protein + " and a little rice or roti";
            default -> "Roti or rice with " + protein + " and seasonal vegetables";
        };
        String snack = lessSugar
                ? "Roasted chana or a handful of nuts, unsweetened buttermilk" : "A fruit with roasted chana or nuts";
        String dinner = "A lighter plate: vegetables, " + protein + " and one or two rotis";
        List<Meal> meals = new ArrayList<>(List.of(new Meal("Breakfast", breakfast), new Meal("Lunch", lunch),
                new Meal("Snack", snack), new Meal("Dinner", dinner)));
        if (conditions.contains(Condition.HIGH_BP) || conditions.contains(Condition.HEART)) {
            meals.add(new Meal("Go easy on", "Salt, pickles, papad and fried food"));
        }
        if (lessSugar) {
            meals.add(new Meal("Go easy on", "Sweets, sugary drinks and fruit juice"));
        }
        return meals;
    }
}
