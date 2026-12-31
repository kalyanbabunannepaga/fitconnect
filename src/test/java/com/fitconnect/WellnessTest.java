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
    void conditionsLeaveOutHardClassesAndChangeMeals() {
        assertTrue(Wellness.avoids(Set.of(Wellness.Condition.HIGH_BP), "HIIT Burn"));
        assertFalse(Wellness.avoids(Set.of(Wellness.Condition.DIABETES), "HIIT Burn"));
        assertTrue(Wellness.meals(Goal.GENERAL, Wellness.Food.VEG, Set.of(Wellness.Condition.DIABETES))
                .stream().anyMatch(m -> m.food().contains("sugary")));
    }
}
