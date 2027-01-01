package com.fitconnect;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fitconnect.booking.BookingService;
import com.fitconnect.booking.ClassSession;
import com.fitconnect.llm.LlmClient;
import com.fitconnect.plan.AiPlanner;
import com.fitconnect.plan.Goal;
import com.fitconnect.plan.MealService;
import com.fitconnect.plan.PlanService;
import com.fitconnect.plan.PlannedClasses;
import com.fitconnect.plan.RulesMealPlanner;
import com.fitconnect.plan.RulesPlanner;
import com.fitconnect.plan.TimeOfDay;
import org.junit.jupiter.api.Test;

import java.time.OffsetDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** Choosing a week of classes, with and without a language model. */
class PlanTest {

    private final List<ClassSession> open = List.of(
            session(1, "Morning Yoga", "2027-01-04T01:00:00Z"),
            session(2, "HIIT Burn", "2027-01-04T13:30:00Z"),
            session(3, "Spin Class", "2027-01-05T13:30:00Z"),
            session(4, "HIIT Burn", "2027-01-06T13:30:00Z"));
    private final LlmClient model = mock(LlmClient.class);

    @Test
    void rulesPickOneClassADayForTheGoal() {
        assertEquals(List.of(2L, 3L), ids(new RulesPlanner().plan(open, Goal.FAT_LOSS, 2).orElseThrow()));
    }

    @Test
    void madeUpAndRepeatedPicksFromTheModelAreDropped() throws Exception {
        when(model.configured()).thenReturn(true);
        when(model.askJson(any(), any())).thenReturn(new ObjectMapper().readTree(
                "{\"picks\":[{\"id\":99},{\"id\":1},{\"id\":2},{\"id\":3},{\"id\":4}]}"));
        assertEquals(List.of(1L, 3L),
                ids(new AiPlanner(model, new RulesPlanner()).plan(open, Goal.GENERAL, 2).orElseThrow()));
    }

    @Test
    void daysTheModelLeftOutAreFilledByTheRules() throws Exception {
        when(model.configured()).thenReturn(true);
        when(model.askJson(any(), any())).thenReturn(new ObjectMapper().readTree("{\"picks\":[{\"id\":3}]}"));
        assertEquals(List.of(2L, 3L, 4L),
                ids(new AiPlanner(model, new RulesPlanner()).plan(open, Goal.FAT_LOSS, 3).orElseThrow()));
    }

    @Test
    void rulesTakeOverWhenTheModelFails() throws Exception {
        when(model.configured()).thenReturn(true);
        when(model.askJson(any(), any())).thenThrow(new IllegalStateException("model is down"));
        BookingService bookings = mock(BookingService.class);
        when(bookings.sessions()).thenReturn(open);

        PlanService.Plan plan = new PlanService(bookings,
                List.of(new AiPlanner(model, new RulesPlanner()), new RulesPlanner()),
                new MealService(List.of(new RulesMealPlanner())))
                .suggest("a@example.com", Goal.GENERAL, TimeOfDay.EVENING, 3,
                        new PlanService.Health(null, null, null, null));

        assertEquals("rules", plan.source());
        assertEquals(7, plan.meals().days().size());
        assertEquals(List.of(2L, 3L, 4L), plan.items().stream().map(i -> i.session().id()).toList());
    }

    private static List<Long> ids(PlannedClasses classes) {
        return classes.items().stream().map(i -> i.session().id()).toList();
    }

    private static ClassSession session(long id, String title, String start) {
        return new ClassSession(id, title, "Coach", OffsetDateTime.parse(start), 10, 0);
    }
}
