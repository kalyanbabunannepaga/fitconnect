package com.fitconnect.assistant;

import com.fitconnect.assistant.AssistantEngine.Answer;
import com.fitconnect.assistant.AssistantEngine.Choice;
import com.fitconnect.auth.CurrentUser;
import com.fitconnect.common.IndiaTime;
import com.fitconnect.insights.InsightService;
import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

import static com.fitconnect.assistant.ModelTools.tool;

/**
 * The model's help for the admin: timetable and members. It can only read and propose, and holds nothing that
 * could change data, so a model that is wrong or tricked changes nothing.
 */
@Component
class AdminModelTools implements ModelTools {

    private static final int MAX_NAME = 80;
    private static final int MAX_SEATS = 200;
    private static final DateTimeFormatter WHEN = DateTimeFormatter.ofPattern("EEE dd MMM, HH:mm", Locale.ENGLISH);

    private final AssistantTools tools;

    private final InsightService insights;

    AdminModelTools(AssistantTools tools, InsightService insights) {
        this.tools = tools;
        this.insights = insights;
    }

    @Override
    public String instructions() {
        return """
                You are the assistant of the FitConnect gym admin. Help manage the timetable and members.
                Use the tools for all facts; never invent classes. To change anything, call the tool: the admin
                then gets a button to confirm it. Never say a change is done. Propose one change at a time.
                Times are India time. For a member, pass the name or email address the admin gave.
                Keep replies short.
                """ + Prices.facts();
    }

    @Override
    public Optional<Answer> proposal(CurrentUser user, String name, JsonNode arguments) {
        return Optional.ofNullable(switch (name) {
            case "add_class" -> add(arguments);
            case "set_seats" -> setSeats(arguments);
            case "cancel_class" -> cancel(arguments.path("slot_id").asLong());
            case "give_free_days" -> member("give_days", "Give 30 free days to ", arguments);
            case "block_member" -> member("block", "Block ", arguments);
            case "unblock_member" -> member("unblock", "Unblock ", arguments);
            default -> null;
        });
    }

    @Override
    public String run(CurrentUser user, String name, JsonNode arguments) {
        return switch (name) {
            case "list_slots" -> {
                String date = arguments.path("date").asText("");
                yield tools.slots(arguments.path("class_name").asText(""),
                        date.isBlank() ? null : LocalDate.parse(date));
            }
            case "class_demand" -> insights.demand().toString();
            case "add_class" -> "Nothing proposed. Give a title, a coach, a future start as YYYY-MM-DDTHH:MM "
                    + "and 1 to " + MAX_SEATS + " seats.";
            case "set_seats", "cancel_class" -> "No upcoming class matches, or the seat number is out of range. "
                    + "Check list_slots.";
            case "give_free_days", "block_member", "unblock_member" ->
                    "Nothing proposed. Give the member's name or email.";
            default -> "Unknown tool";
        };
    }

    @Override
    public List<Object> list() {
        Map<String, Object> text = Map.of("type", "string");
        Map<String, Object> number = Map.of("type", "integer");
        return List.of(
                tool("list_slots", "Upcoming classes. date is optional, YYYY-MM-DD",
                        Map.of("class_name", text, "date", text)),
                tool("class_demand", "How full each kind of class is this week, who is waiting, and the slot to add",
                        Map.of()),
                tool("add_class", "Add one class. starts_at is India time, YYYY-MM-DDTHH:MM",
                        Map.of("title", text, "trainer", text, "starts_at", text, "capacity", number)),
                tool("set_seats", "Change the number of seats of a class",
                        Map.of("slot_id", number, "capacity", number)),
                tool("cancel_class", "Cancel a class and refund its bookings", Map.of("slot_id", number)),
                tool("give_free_days", "Give a member 30 free days of membership", Map.of("member", text)),
                tool("block_member", "Stop a member logging in", Map.of("member", text)),
                tool("unblock_member", "Let a blocked member log in again", Map.of("member", text)));
    }

    private Answer add(JsonNode arguments) {
        String title = arguments.path("title").asText("").trim();
        String trainer = arguments.path("trainer").asText("").trim();
        int seats = arguments.path("capacity").asInt();
        LocalDateTime starts;
        try {
            starts = LocalDateTime.parse(arguments.path("starts_at").asText(""));
        } catch (DateTimeParseException e) {
            return null;
        }
        if (title.isEmpty() || trainer.isEmpty() || title.length() > MAX_NAME || trainer.length() > MAX_NAME
                || seats < 1 || seats > MAX_SEATS || !starts.isAfter(LocalDateTime.now(IndiaTime.ZONE))) {
            return null;
        }
        String when = starts.atZone(IndiaTime.ZONE).toOffsetDateTime().toString();
        return propose("Add " + title + " with " + trainer + " on " + WHEN.format(starts) + ", " + seats + " seats?",
                new AdminAction("add_class", null, seats, title, trainer, when, null));
    }

    private Answer setSeats(JsonNode arguments) {
        long slot = arguments.path("slot_id").asLong();
        int seats = arguments.path("capacity").asInt();
        String found = tools.describeSlot(slot);
        return found == null || seats < 1 || seats > MAX_SEATS ? null
                : propose("Set " + found + " to " + seats + " seats?",
                new AdminAction("set_seats", slot, seats, null, null, null, null));
    }

    private Answer cancel(long slot) {
        String found = tools.describeSlot(slot);
        return found == null ? null : propose("Cancel " + found + "? Every booking is cancelled and refunded.",
                new AdminAction("cancel_class", slot, null, null, null, null, null));
    }

    // The member is looked up by the admin's browser, which then shows who it found before doing anything.
    private Answer member(String type, String ask, JsonNode arguments) {
        String member = arguments.path("member").asText("").trim();
        return member.isEmpty() || member.length() > 120 ? null : propose(ask + member + "?",
                new AdminAction(type, null, null, null, null, null, member));
    }

    private static Answer propose(String question, AdminAction action) {
        return Answer.of(question, new Choice("Confirm", "", action), new Choice("Not now", "classes today"));
    }
}
