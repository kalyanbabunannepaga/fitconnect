package com.fitconnect.plan;

import com.fasterxml.jackson.databind.JsonNode;
import com.fitconnect.booking.ClassSession;
import com.fitconnect.common.IndiaTime;
import com.fitconnect.llm.LlmClient;
import com.fitconnect.llm.ModelText;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Lets the language model choose. It only sees the goal and the class list, nothing about the member,
 * and its answer is checked: classes it made up or repeated are dropped, and missing days are filled by rules.
 */
@Component
@Order(1)
public class AiPlanner implements ClassPlanner {

    private static final Logger log = LoggerFactory.getLogger(AiPlanner.class);
    private static final DateTimeFormatter WHEN = DateTimeFormatter.ofPattern("EEE yyyy-MM-dd HH:mm", Locale.ENGLISH);

    private static final String SYSTEM = """
            You plan a week of gym classes. Choose only ids from the list, at most one class per date, and exactly
            as many dates as the days asked when the list allows it.
            Most classes should suit the goal: STRENGTH means Strength and HIIT, FAT_LOSS means HIIT and Spin,
            FLEXIBILITY means Yoga, GENERAL means a mix of everything.
            HIIT, Spin and Strength are hard. Leave a rest day or a yoga day between hard days when you can,
            and avoid the same class twice in a row.
            Each reason is at most 15 words, speaks to the member, and says what this class does for the goal or
            why it comes on that day. No two reasons may be the same.
            Answer as JSON: {"summary": "one sentence on how the week is built", "picks": [{"id": 1, "reason": "..."}]}.
            Give no medical or diet advice.""";

    private final LlmClient model;
    private final RulesPlanner rules;

    public AiPlanner(LlmClient model, RulesPlanner rules) {
        this.model = model;
        this.rules = rules;
    }

    @Override
    public Optional<PlannedClasses> plan(List<ClassSession> open, Goal goal, int days) {
        if (!model.configured()) {
            return Optional.empty();
        }
        try {
            String list = open.stream().map(AiPlanner::line).collect(Collectors.joining("\n"));
            JsonNode answer = model.askJson(SYSTEM, "Goal: " + goal + ". Days: " + days + ".\n" + list);
            List<PlannedClasses.Item> items = checked(answer.path("picks"), open, days);
            fill(items, open, goal, days);
            return items.isEmpty() ? Optional.empty() : Optional.of(new PlannedClasses("ai",
                    ModelText.clean(answer.path("summary").asText("")), items));
        } catch (IOException | RuntimeException e) {
            log.warn("Language model call failed, so another planner is used", e);
            return Optional.empty();
        }
    }

    private static String line(ClassSession session) {
        return session.id() + " | " + session.title() + " | " + IndiaTime.at(session.startsAt()).format(WHEN);
    }

    /** Keeps only real classes, one per date, and no more than asked for. */
    private static List<PlannedClasses.Item> checked(JsonNode picks, List<ClassSession> open, int days) {
        Map<Long, ClassSession> byId = open.stream().collect(Collectors.toMap(ClassSession::id, s -> s));
        Set<LocalDate> used = new HashSet<>();
        List<PlannedClasses.Item> items = new ArrayList<>();
        for (JsonNode pick : picks) {
            ClassSession session = byId.get(pick.path("id").asLong());
            if (session != null && items.size() < days
                    && used.add(date(session))) {
                items.add(new PlannedClasses.Item(session, ModelText.clean(pick.path("reason").asText(""))));
            }
        }
        return items;
    }

    /** Adds classes on unused dates when the model chose too few. An empty answer stays empty: the rules take over. */
    private void fill(List<PlannedClasses.Item> items, List<ClassSession> open, Goal goal, int days) {
        Set<LocalDate> used = items.stream().map(item -> date(item.session())).collect(Collectors.toSet());
        List<ClassSession> left = open.stream().filter(session -> !used.contains(date(session))).toList();
        if (!items.isEmpty() && items.size() < days && !left.isEmpty()) {
            rules.plan(left, goal, days - items.size()).ifPresent(more -> items.addAll(more.items()));
        }
        items.sort(Comparator.comparing(item -> item.session().startsAt()));
    }

    private static LocalDate date(ClassSession session) {
        return IndiaTime.at(session.startsAt()).toLocalDate();
    }
}
