package com.fitconnect.mcp;

import com.fitconnect.assistant.AssistantTools;
import com.fitconnect.auth.CurrentUser;
import com.fitconnect.common.ApiException;
import com.fitconnect.common.RateLimiter;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;

/**
 * Gym actions offered to AI apps over MCP (Model Context Protocol).
 * Who is asking always comes from the login token, never from a tool argument,
 * so a model cannot act for another member. Booking rules are the same ones the
 * web buttons use.
 */
@Component
public class GymMcpTools {

    private static final int CALLS_PER_MINUTE = 60;
    private static final String CONFIRM = "True only after the member has said yes to this exact change";

    private final AssistantTools gym;
    private final RateLimiter limits;

    public GymMcpTools(AssistantTools gym, RateLimiter limits) {
        this.gym = gym;
        this.limits = limits;
    }

    /** Upcoming classes, optionally by name and day. */
    @Tool(name = "list_classes", description = "Upcoming gym classes with slot numbers and free seats")
    public String listClasses(
            @ToolParam(required = false, description = "Part of a class name, such as yoga") String className,
            @ToolParam(required = false, description = "One day, as yyyy-MM-dd (India time)") String date) {
        member();
        return gym.slots(className == null ? "" : className, parse(date));
    }

    /** The caller's own active bookings. */
    @Tool(name = "my_bookings", description = "The member's active bookings with their booking codes")
    public String myBookings() {
        return gym.myBookings(member());
    }

    /** Holds a seat once the member has agreed. Payment never happens through MCP. */
    @Tool(name = "book_class", description = "Hold a seat in a class. Payment is then completed on the website.")
    public String bookClass(@ToolParam(description = "Slot number from list_classes") long slotId,
                            @ToolParam(description = CONFIRM) boolean confirmed) {
        CurrentUser user = member();
        if (!confirmed) {
            return "Nothing booked yet. Ask the member to confirm slot " + slotId + " first.";
        }
        return gym.book(user, slotId);
    }

    /** Moves one of the caller's own bookings once the member has agreed. */
    @Tool(name = "reschedule_booking", description = "Move a booking to another slot of the same class")
    public String rescheduleBooking(@ToolParam(description = "Booking code from my_bookings") String bookingCode,
                                    @ToolParam(description = "New slot number") long slotId,
                                    @ToolParam(description = CONFIRM) boolean confirmed) {
        CurrentUser user = member();
        if (!confirmed) {
            return "Nothing moved yet. Ask the member to confirm the move first.";
        }
        return gym.reschedule(user, bookingCode, slotId);
    }

    /** Cancels one of the caller's own bookings once the member has agreed. */
    @Tool(name = "cancel_booking", description = "Cancel a booking")
    public String cancelBooking(@ToolParam(description = "Booking code from my_bookings") String bookingCode,
                                @ToolParam(description = CONFIRM) boolean confirmed) {
        CurrentUser user = member();
        if (!confirmed) {
            return "Nothing cancelled yet. Ask the member to confirm first.";
        }
        return gym.cancel(user, bookingCode);
    }

    /** The logged-in member. Tools run on the request thread, so the security context is there. */
    private CurrentUser member() {
        var authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !(authentication.getPrincipal() instanceof Jwt jwt)) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "Please log in");
        }
        CurrentUser user = CurrentUser.from(jwt);
        limits.check("mcp:" + user.id(), CALLS_PER_MINUTE);
        return user;
    }

    private static LocalDate parse(String date) {
        if (date == null || date.isBlank()) {
            return null;
        }
        try {
            return LocalDate.parse(date);
        } catch (DateTimeParseException e) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Give the date as yyyy-MM-dd");
        }
    }
}
