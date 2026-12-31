package com.fitconnect.plan;

import com.fitconnect.booking.ClassSession;
import com.fitconnect.common.IndiaTime;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.stream.Collectors;

/** Chooses by fixed rules. It always has an answer, so it comes last. */
@Component
@Order(2)
public class RulesPlanner implements ClassPlanner {

    /** Earliest days first; on each day the class that suits the goal and was picked least so far. */
    @Override
    public Optional<PlannedClasses> plan(List<ClassSession> open, Goal goal, int days) {
        List<String> wanted = wanted(goal);
        Map<String, Integer> used = new HashMap<>();
        List<PlannedClasses.Item> items = new ArrayList<>();
        Map<LocalDate, List<ClassSession>> byDay = open.stream()
                .sorted(Comparator.comparing(ClassSession::startsAt))
                .collect(Collectors.groupingBy(s -> IndiaTime.at(s.startsAt()).toLocalDate(), TreeMap::new,
                        Collectors.toList()));
        for (List<ClassSession> day : byDay.values()) {
            if (items.size() == days) {
                break;
            }
            ClassSession best = day.stream().min(Comparator
                    .<ClassSession>comparingInt(s -> suits(s, wanted) ? 0 : 1)
                    .thenComparingInt(s -> used.getOrDefault(s.title(), 0))
                    .thenComparingInt(s -> rank(s, wanted))).orElseThrow();
            used.merge(best.title(), 1, Integer::sum);
            items.add(new PlannedClasses.Item(best,
                    suits(best, wanted) ? "Suits your goal" : "Keeps you active on this day"));
        }
        return Optional.of(new PlannedClasses("rules", items.size() + " classes for your goal, one a day.", items));
    }

    private static List<String> wanted(Goal goal) {
        return switch (goal) {
            case STRENGTH -> List.of("Strength", "HIIT");
            case FAT_LOSS -> List.of("HIIT", "Spin");
            case FLEXIBILITY -> List.of("Yoga");
            case GENERAL -> List.of("Strength", "Yoga", "Spin", "HIIT");
        };
    }

    private static boolean suits(ClassSession session, List<String> wanted) {
        return rank(session, wanted) < wanted.size();
    }

    private static int rank(ClassSession session, List<String> wanted) {
        for (int i = 0; i < wanted.size(); i++) {
            if (session.title().contains(wanted.get(i))) {
                return i;
            }
        }
        return wanted.size();
    }
}
