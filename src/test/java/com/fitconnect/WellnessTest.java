package com.fitconnect;

import com.fitconnect.plan.Goal;
import com.fitconnect.plan.Wellness;
import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertFalse;

/** Fixed health rules. */
class WellnessTest {

    @Test
    void bmiAndTheUnderweightGuard() {
        assertEquals(22.9, Wellness.body(175, 70).bmi());
        assertEquals(Goal.GENERAL, Wellness.safeGoal(Goal.FAT_LOSS, Wellness.body(180, 55)));
    }

    @Test
    void conditionsLeaveOutHardClassesAndAddFoodTips() {
        assertTrue(Wellness.avoids(Set.of(Wellness.Condition.HIGH_BP), "HIIT Burn"));
        assertFalse(Wellness.avoids(Set.of(Wellness.Condition.DIABETES), "HIIT Burn"));
        assertTrue(tips(null, Wellness.Condition.DIABETES).contains("sugary"));
        assertTrue(tips(null, Wellness.Condition.HIGH_BP).contains("salt"));
        assertTrue(tips(null, Wellness.Condition.THYROID).contains("thyroid"));
    }

    @Test
    void portionsFollowTheBmi() {
        assertTrue(tips(Wellness.body(180, 55)).contains("bigger portions"));
        assertTrue(tips(Wellness.body(170, 80)).contains("rice less"));
        assertEquals(1, Wellness.foodTips(Goal.GENERAL, Wellness.body(170, 62), Set.of()).size());
    }

    private static String tips(Wellness.Body body, Wellness.Condition... conditions) {
        return String.join(" ", Wellness.foodTips(Goal.GENERAL, body, Set.of(conditions)));
    }
}
