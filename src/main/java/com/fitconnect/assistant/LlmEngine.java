package com.fitconnect.assistant;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fitconnect.auth.CurrentUser;
import com.fitconnect.common.ApiException;
import com.fitconnect.common.IndiaTime;
import com.fitconnect.llm.LlmClient;
import com.fitconnect.llm.ModelText;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * A language model with tool calling. The model can read, but it cannot book, move, cancel or write to the
 * admin. When it asks to, the member gets a Confirm button, and only that tap runs the change (as an exact
 * command, without the model). So a confused or tricked model cannot change anything.
 */
@Component
public class LlmEngine implements AssistantEngine {

    /** The Confirm button sends the whole message back as a chat message, which may have 500 characters. */
    static final int MAX_ADMIN_MESSAGE = 450;

    private static final int MAX_ROUNDS = 5;
    private static final String SYSTEM = """
            You are the FitConnect gym assistant. Help with class slots, bookings and messages to the admin.
            Use the tools for all facts; never invent slots or bookings. To book, move, cancel or write to the
            admin, call the tool: the member then gets a button to confirm it. Never say a change is done.
            Keep replies short.
            Slot numbers (#7) and booking codes are for tool calls only: never show them to the member.""";

    private final AssistantTools tools;
    private final ObjectMapper json;
    private final LlmClient model;

    public LlmEngine(AssistantTools tools, ObjectMapper json, LlmClient model) {
        this.tools = tools;
        this.json = json;
        this.model = model;
    }

    /** Whether there is a model to ask. */
    public boolean configured() {
        return model.configured();
    }

    @Override
    public String mode() {
        return "ai";
    }

    @Override
    public Answer reply(CurrentUser user, List<Turn> history, String message) {
        List<Object> messages = conversation(history, message);
        for (int round = 0; round < MAX_ROUNDS; round++) {
            JsonNode answer = model.chat(messages, toolList());
            JsonNode calls = answer.path("tool_calls");
            if (!calls.isArray() || calls.isEmpty()) {
                return Answer.of(ModelText.clean(answer.path("content").asText("Sorry, I have no answer.")));
            }
            // Send back only the standard fields; some models add others that the API rejects.
            messages.add(Map.of("role", "assistant", "content", answer.path("content").asText(""),
                    "tool_calls", calls));
            for (JsonNode call : calls) {
                Answer proposal = proposal(user, call.path("function"));
                if (proposal != null) {
                    return proposal;
                }
                messages.add(Map.of("role", "tool", "tool_call_id", call.path("id").asText(),
                        "content", run(user, call.path("function"))));
            }
        }
        return Answer.of("That took too many steps. Please ask in a simpler way.");
    }

    private static List<Object> conversation(List<Turn> history, String message) {
        LocalDate today = IndiaTime.today();
        List<Object> messages = new ArrayList<>();
        messages.add(Map.of("role", "system", "content",
                SYSTEM + " Today is " + today.getDayOfWeek() + " " + today + ". Write plain text, no markdown."));
        for (Turn turn : history) {
            messages.add(Map.of("role", "assistant".equals(turn.role()) ? "assistant" : "user",
                    "content", turn.text()));
        }
        messages.add(Map.of("role", "user", "content", message));
        return messages;
    }

    /** The Confirm button for a change the model asked for, or null if this call changes nothing. */
    private Answer proposal(CurrentUser user, JsonNode function) {
        JsonNode arguments;
        try {
            arguments = arguments(function);
        } catch (IOException e) {
            return null; // run() tells the model its arguments were unreadable
        }
        String booking = arguments.path("booking_id").asText("").toLowerCase(Locale.ROOT);
        long slot = arguments.path("slot_id").asLong();
        return switch (function.path("name").asText()) {
            case "book_slot" -> {
                String to = tools.describeSlot(slot);
                yield to == null ? null : confirm("Book " + to + "?", "book " + slot);
            }
            case "cancel_booking" -> {
                String from = tools.describe(user, booking);
                yield from == null ? null : confirm("Cancel " + from + "?", "cancel " + booking);
            }
            case "reschedule_booking" -> {
                String from = tools.describe(user, booking);
                String to = tools.describeSlot(slot);
                yield from == null || to == null ? null
                        : confirm("Move " + from + " to " + to + "?", "move " + booking + " to " + slot);
            }
            case "contact_admin" -> {
                String text = arguments.path("message").asText("").trim();
                yield text.isEmpty() || text.length() > MAX_ADMIN_MESSAGE ? null
                        : confirm("Send this to the front desk?\n" + text, "admin: " + text);
            }
            default -> null;
        };
    }

    private static Answer confirm(String question, String command) {
        return Answer.of(question, new Choice("Confirm", command), new Choice("Not now", "my bookings"));
    }

    private String run(CurrentUser user, JsonNode function) {
        try {
            JsonNode arguments = arguments(function);
            return switch (function.path("name").asText()) {
                case "list_slots" -> {
                    String date = arguments.path("date").asText("");
                    yield tools.slots(arguments.path("class_name").asText(""),
                            date.isBlank() ? null : LocalDate.parse(date));
                }
                case "my_bookings" -> tools.myBookings(user);
                // Changes never run here. Reaching this means proposal() found nothing to confirm.
                case "book_slot", "cancel_booking", "reschedule_booking" ->
                        "No upcoming slot or active booking matches. Check list_slots and my_bookings.";
                case "contact_admin" ->
                        "Nothing was sent. Give a message of 1 to " + MAX_ADMIN_MESSAGE + " characters.";
                default -> "Unknown tool";
            };
        } catch (ApiException e) {
            return e.getMessage();
        } catch (DateTimeParseException e) {
            return "The date must look like 2027-01-31";
        } catch (IOException e) {
            return "Could not read the tool arguments";
        }
    }

    private JsonNode arguments(JsonNode function) throws IOException {
        return json.readTree(function.path("arguments").asText("{}"));
    }

    private static List<Object> toolList() {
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

    private static Object tool(String name, String description, Map<String, Object> properties) {
        return Map.of("type", "function", "function", Map.of("name", name, "description", description,
                "parameters", Map.of("type", "object", "properties", properties)));
    }
}
