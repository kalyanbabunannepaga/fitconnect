package com.fitconnect.assistant;

import com.fitconnect.assistant.AssistantEngine.Answer;
import com.fitconnect.assistant.AssistantEngine.Choice;
import com.fitconnect.auth.CurrentUser;
import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

import static com.fitconnect.assistant.ModelTools.tool;

/** The model's help for a member: their own bookings and messages to the front desk. */
@Component
class MemberModelTools implements ModelTools {

    static final int MAX_ADMIN_MESSAGE = 450;

    private final AssistantTools tools;

    MemberModelTools(AssistantTools tools) {
        this.tools = tools;
    }

    @Override
    public String instructions() {
        return """
                You are the FitConnect gym assistant. Help with class slots, bookings and messages to the admin.
                Use the tools for all facts; never invent slots or bookings. To book, move, cancel or write to the
                admin, call the tool: the member then gets a button to confirm it. Never say a change is done.
                Keep replies short.
                Slot numbers (#7) and booking codes are for tool calls only: never show them to the member.
                """ + Prices.facts();
    }

    @Override
    public Optional<Answer> proposal(CurrentUser user, String name, JsonNode arguments) {
        String booking = arguments.path("booking_id").asText("").toLowerCase(Locale.ROOT);
        long slot = arguments.path("slot_id").asLong();
        return Optional.ofNullable(switch (name) {
            case "book_slot" -> {
                String to = tools.describeSlot(slot);
                yield to == null ? null : confirm("Book " + to + "?", new ChatCommand.Book(slot));
            }
            case "cancel_booking" -> {
                String from = tools.describe(user, booking);
                yield from == null ? null : confirm("Cancel " + from + "?", new ChatCommand.Cancel(booking));
            }
            case "reschedule_booking" -> {
                String from = tools.describe(user, booking);
                String to = tools.describeSlot(slot);
                yield from == null || to == null ? null
                        : confirm("Move " + from + " to " + to + "?", new ChatCommand.Move(booking, slot));
            }
            case "contact_admin" -> {
                String text = arguments.path("message").asText("").trim();
                yield text.isEmpty() || text.length() > MAX_ADMIN_MESSAGE ? null
                        : confirm("Send this to the front desk?\n" + text, new ChatCommand.TellAdmin(text));
            }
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
            case "my_bookings" -> tools.myBookings(user);
            case "book_slot", "cancel_booking", "reschedule_booking" ->
                    "No upcoming slot or active booking matches. Check list_slots and my_bookings.";
            case "contact_admin" ->
                    "Nothing was sent. Give a message of 1 to " + MAX_ADMIN_MESSAGE + " characters.";
            default -> "Unknown tool";
        };
    }

    @Override
    public List<Object> list() {
        Map<String, Object> text = Map.of("type", "string");
        Map<String, Object> number = Map.of("type", "integer");
        return List.of(
                tool("list_slots", "Upcoming class slots. date is optional, YYYY-MM-DD",
                        Map.of("class_name", text, "date", text)),
                tool("my_bookings", "The member's active bookings", Map.of()),
                tool("book_slot", "Hold a seat in a slot", Map.of("slot_id", number)),
                tool("cancel_booking", "Cancel a booking", Map.of("booking_id", text)),
                tool("reschedule_booking", "Move a booking to another slot of the same class",
                        Map.of("booking_id", text, "slot_id", number)),
                tool("contact_admin", "Send a message to the gym admin, at most " + MAX_ADMIN_MESSAGE + " characters",
                        Map.of("message", text)));
    }

    private static Answer confirm(String question, ChatCommand command) {
        return Answer.of(question, new Choice("Confirm", command.text()), new Choice("Not now", "my bookings"));
    }
}
