package com.fitconnect.plan;

import com.fitconnect.booking.BookingService;
import com.fitconnect.booking.BookingStatus;
import com.fitconnect.booking.ClassSession;
import com.fitconnect.common.IndiaTime;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.stream.Collectors;

/**
 * Suggests a week of classes with a menu. It works out which classes are possible for this member and
 * lets the planners choose among those. Body measurements and health conditions stay in {@link Wellness}.
 */
@Service
public class PlanService {

    /** The whole suggestion. The source is who chose the classes; notes are always fixed rules. */
    public record Plan(String source, String summary, List<PlannedClasses.Item> items, Wellness.Body body,
                       List<String> notes, MealService.Meals meals) {
    }

    /** What the member says about themselves. Every part is optional. */
    public record Health(Wellness.Food food, Integer heightCm, Integer weightKg, Set<Wellness.Condition> conditions) {
    }

    private final BookingService bookings;
    private final List<ClassPlanner> planners;
    private final MealService meals;

    public PlanService(BookingService bookings, List<ClassPlanner> planners, MealService meals) {
        this.bookings = bookings;
        this.planners = planners;
        this.meals = meals;
    }

    /** Plans up to this many days. Nothing is booked, and nothing the member says here is stored. */
    public Plan suggest(String email, Goal asked, TimeOfDay time, int days, Health health) {
        Set<Wellness.Condition> conditions = health.conditions() == null ? Set.of() : health.conditions();
        Wellness.Body body = Wellness.body(health.heightCm(), health.weightKg());
        Goal goal = Wellness.safeGoal(asked, body);
        Wellness.Food food = health.food() == null ? Wellness.Food.VEG : health.food();
        List<ClassSession> open = possible(email, time, conditions);
        // Classes and meals may both ask the language model, so they are planned side by side.
        try (ExecutorService pool = Executors.newVirtualThreadPerTaskExecutor()) {
            CompletableFuture<MealService.Meals> menu =
                    CompletableFuture.supplyAsync(() -> meals.suggest(goal, food, body, conditions), pool);
            PlannedClasses classes = choose(open, goal, days);
            return new Plan(classes.source(), classes.summary(), classes.items(), body,
                    Wellness.notes(conditions, asked, body), menu.join());
        }
    }

    /** Classes with a free seat, at the right time, safe for the member, on days without a booking. */
    private List<ClassSession> possible(String email, TimeOfDay time, Set<Wellness.Condition> conditions) {
        Set<LocalDate> busy = bookings.mine(email).stream()
                .filter(b -> BookingStatus.active(b.status()))
                .map(b -> IndiaTime.at(b.startsAt()).toLocalDate())
                .collect(Collectors.toSet());
        return bookings.sessions().stream()
                .filter(s -> s.booked() < s.capacity())
                .filter(s -> time.fits(IndiaTime.at(s.startsAt())))
                .filter(s -> !Wellness.avoids(conditions, s.title()))
                .filter(s -> !busy.contains(IndiaTime.at(s.startsAt()).toLocalDate()))
                .toList();
    }

    private PlannedClasses choose(List<ClassSession> open, Goal goal, int days) {
        if (open.isEmpty()) {
            return new PlannedClasses("rules", "No suitable free class matches. Try another time of day.", List.of());
        }
        return planners.stream()
                .map(planner -> planner.plan(open, goal, days))
                .flatMap(Optional::stream)
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("No planner had an answer"));
    }
}
