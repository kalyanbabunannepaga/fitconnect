package com.fitconnect.plan;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * Fixed rules for BMI, health conditions and food tips. General guidance only, not medical advice.
 * These details are used for one answer: they are not saved and not sent to the language model.
 */
public final class Wellness {

    /** What a member eats. Each one also eats everything before it, which {@link Dish#fits} relies on. */
    public enum Food { VEG, EGG, NON_VEG }

    /** Health conditions that change which classes and meals are suggested. */
    public enum Condition { DIABETES, HIGH_BP, HEART, ASTHMA, KNEE_PAIN, BACK_PAIN, THYROID }

    /** Body mass index and the band it falls in. */
    public record Body(double bmi, String band) {
    }

    private static final double UNDERWEIGHT = 18.5;
    private static final double OVERWEIGHT = 23;

    private Wellness() {
    }

    /** Bands follow the cut-offs commonly used for Indian adults. Null when height or weight is missing. */
    public static Body body(Integer heightCm, Integer weightKg) {
        if (heightCm == null || weightKg == null) {
            return null;
        }
        double metres = heightCm / 100.0;
        double bmi = Math.round(weightKg / (metres * metres) * 10) / 10.0;
        String band = bmi < UNDERWEIGHT ? "Underweight"
                : bmi < OVERWEIGHT ? "Healthy range" : bmi < 25 ? "Overweight" : "Obese range";
        return new Body(bmi, band);
    }

    /** Fat loss is not planned for someone who is already underweight. */
    public static Goal safeGoal(Goal goal, Body body) {
        return goal == Goal.FAT_LOSS && underweight(body) ? Goal.GENERAL : goal;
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

    /** Whether the BMI is below the healthy range. False when it is not known. */
    public static boolean underweight(Body body) {
        return body != null && body.bmi() < UNDERWEIGHT;
    }

    /** Whether the BMI is above the healthy range. False when it is not known. */
    public static boolean overweight(Body body) {
        return body != null && body.bmi() >= OVERWEIGHT;
    }

    /** How much to eat for the goal and BMI, then what to go easy on. The body may be null. */
    public static List<String> foodTips(Goal goal, Body body, Set<Condition> conditions) {
        List<String> tips = new ArrayList<>();
        tips.add(switch (goal) {
            case STRENGTH -> "Have a good source of protein at every meal, and eat within two hours after class.";
            case FAT_LOSS -> "Fill half your plate with vegetables, and keep rice or roti to a quarter.";
            case FLEXIBILITY -> "Keep meals light before class, and leave two hours between a meal and yoga.";
            case GENERAL -> "Aim for a plate of half vegetables, a quarter protein and a quarter rice or roti.";
        });
        if (underweight(body)) {
            tips.add("Take slightly bigger portions, and add nuts or curd between meals.");
        } else if (overweight(body)) {
            tips.add("Take one roti or a small cup of rice less than usual. Do not skip meals.");
        }
        if (conditions.contains(Condition.HIGH_BP) || conditions.contains(Condition.HEART)) {
            tips.add("Go easy on salt, pickles, papad and fried food.");
        }
        if (conditions.contains(Condition.DIABETES)) {
            tips.add("Go easy on sweets, sugary drinks and fruit juice, and keep rice portions small.");
        }
        if (conditions.contains(Condition.THYROID)) {
            tips.add("If you take thyroid tablets, ask your doctor how long to wait before eating.");
        }
        return tips;
    }
}
