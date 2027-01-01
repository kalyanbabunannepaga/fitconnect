package com.fitconnect.assistant;

import com.fitconnect.assistant.AssistantEngine.Answer;
import com.fitconnect.auth.CurrentUser;
import com.fitconnect.membership.MembershipService;
import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static com.fitconnect.assistant.ModelTools.tool;

/**
 * What the model may do when it answers at the front desk: look things up for the member who wrote, nothing
 * else. Nobody taps Confirm on an automatic reply, so no tool here can change or propose anything.
 */
@Component
class DeskModelTools implements ModelTools {

    private final AssistantTools tools;
    private final MembershipService memberships;

    DeskModelTools(AssistantTools tools, MembershipService memberships) {
        this.tools = tools;
        this.memberships = memberships;
    }

    @Override
    public String instructions() {
        return """
                You answer members at the front desk of the FitConnect gym in Gachibowli, Hyderabad (a demo, not a
                real gym). The first class is at 6:30 am and the last starts at 8 pm. A member can cancel a class
                before it starts, with a refund, or move a paid booking to another time of the same class, both
                under My bookings. A full class has a waitlist: a freed seat is held 10 minutes for the next person.
                Cancelling a membership gives no refund.
                You cannot change anything. Never say you did. For anything you cannot answer from these facts and
                your tools, such as a payment problem or a complaint, say the front desk will follow up.
                Keep replies short.
                """ + Prices.facts();
    }

    @Override
    public Optional<Answer> proposal(CurrentUser user, String name, JsonNode arguments) {
        return Optional.empty();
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
            case "my_membership" -> {
                MembershipService.Status status = memberships.status(user.email());
                yield status.active() ? "Active until " + status.validUntil() : "No running membership or trial";
            }
            default -> "Unknown tool";
        };
    }

    @Override
    public List<Object> list() {
        Map<String, Object> text = Map.of("type", "string");
        return List.of(
                tool("list_slots", "Upcoming class slots. date is optional, YYYY-MM-DD",
                        Map.of("class_name", text, "date", text)),
                tool("my_bookings", "The member's active bookings", Map.of()),
                tool("my_membership", "Whether the member's membership is running, and until when", Map.of()));
    }
}
