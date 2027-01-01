package com.fitconnect.assistant;

import com.fitconnect.assistant.AssistantEngine.Choice;
import com.fitconnect.auth.CurrentUser;
import com.fitconnect.booking.BookingService;
import com.fitconnect.booking.BookingStatus;
import com.fitconnect.booking.BookingView;
import com.fitconnect.booking.CheckoutService;
import com.fitconnect.booking.ClassSession;
import com.fitconnect.common.IndiaTime;
import com.fitconnect.support.SupportService;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * The only actions an assistant can take. Each one runs as the logged-in member
 * and goes through the same services as the buttons, so the same rules apply.
 */
@Component
public class AssistantTools {

    private static final int MAX_SLOTS = 8;
    private static final int MAX_BOOKINGS = 5;
    private static final int MAX_MESSAGE = 1000;
    private static final DateTimeFormatter WHEN =
            DateTimeFormatter.ofPattern("EEE dd MMM, HH:mm", Locale.ENGLISH).withZone(IndiaTime.ZONE);

    private final BookingService bookings;
    private final CheckoutService checkout;
    private final SupportService support;

    public AssistantTools(BookingService bookings, CheckoutService checkout, SupportService support) {
        this.bookings = bookings;
        this.checkout = checkout;
        this.support = support;
    }

    /** Upcoming slots, optionally only for one day (India time). */
    public String slots(String classNameFilter, LocalDate day) {
        String list = upcoming(classNameFilter, day)
                .limit(MAX_SLOTS)
                .map(s -> "#%d %s, %s, %d seats left".formatted(s.id(), s.title(),
                        WHEN.format(s.startsAt()), s.capacity() - s.booked()))
                .collect(Collectors.joining("\n"));
        return list.isEmpty() ? "No upcoming slots match." : list;
    }

    /** One button per open slot, for one class and day if asked. */
    public List<Choice> slotChoices(String classNameFilter, LocalDate day) {
        return upcoming(classNameFilter, day)
                .filter(s -> s.capacity() > s.booked())
                .limit(MAX_SLOTS)
                .map(s -> new Choice(label(s), new ChatCommand.Book(s.id()).text()))
                .toList();
    }

    /** One button per active booking; the command gets the booking code appended. */
    public List<Choice> bookingChoices(CurrentUser user, String verb,
                                       Function<String, ChatCommand> command) {
        return active(user).stream()
                .limit(MAX_BOOKINGS)

                        .map(b -> new Choice(verb + " " + b.title() + ", " + WHEN.format(b.startsAt()),
                        command.apply(shortId(b)).text()))
                .toList();
    }

    /** Buttons to move one booking to another slot of the same class. */
    public List<Choice> moveChoices(CurrentUser user, String bookingRef) {
        BookingView b = find(user, bookingRef);
        if (b == null) {
            return List.of();
        }
        return bookings.sessions().stream()
                .filter(s -> s.title().equals(b.title()) && s.id() != b.sessionId() && s.capacity() > s.booked())
                .limit(MAX_BOOKINGS)
                .map(s -> new Choice(label(s), new ChatCommand.Move(shortId(b), s.id()).text()))
                .toList();
    }

    /** Class and time of one of the member's active bookings, or null if the code matches none of theirs. */
    public String describe(CurrentUser user, String bookingRef) {
        BookingView b = find(user, bookingRef);
        return b == null ? null : b.title() + " on " + WHEN.format(b.startsAt());
    }

    /** Name, time and free seats of one upcoming slot, or null if there is none with this number. */
    public String describeSlot(long slotId) {
        return bookings.sessions().stream()
                .filter(s -> s.id() == slotId)
                .map(AssistantTools::label)
                .findFirst().orElse(null);
    }

    private Stream<ClassSession> upcoming(String classNameFilter, LocalDate day) {
        String filter = classNameFilter.toLowerCase(Locale.ROOT).trim();
        return bookings.sessions().stream()
                .filter(s -> s.title().toLowerCase(Locale.ROOT).contains(filter))
                .filter(s -> day == null || IndiaTime.at(s.startsAt()).toLocalDate().equals(day));
    }

    private static String label(ClassSession s) {
        return "%s, %s · %d left".formatted(s.title(), WHEN.format(s.startsAt()), s.capacity() - s.booked());
    }

    /** The member's active bookings, one per line, starting with the booking code. */
    public String myBookings(CurrentUser user) {
        String list = active(user).stream()
                .map(b -> "%s %s, %s, %s".formatted(shortId(b), b.title(), WHEN.format(b.startsAt()),
                        BookingStatus.PENDING.is(b.status()) ? "payment pending" : "confirmed"))
                .collect(Collectors.joining("\n"));
        return list.isEmpty() ? "You have no active bookings." : list;
    }

    /**
     * Holds a seat. Payment is still needed.
     *
     * @throws com.fitconnect.common.ApiException if the class is full or the person has no membership
     */
    public String book(CurrentUser user, long slotId) {
        checkout.start(user.id() + ":" + UUID.randomUUID(), slotId, user.email());
        return "Your seat is held for 10 minutes. Pay in My bookings to confirm it.";
    }

    /** Cancels one of the member's own bookings and starts any refund. */
    public String cancel(CurrentUser user, String bookingRef) {
        BookingView b = find(user, bookingRef);
        if (b == null) {
            return "I could not find that booking.";
        }
        checkout.cancel(b.id(), user.email());
        return "Cancelled " + b.title() + " on " + WHEN.format(b.startsAt()) + ".";
    }

    /** Moves one of the member's own bookings to another slot of the same class. */
    public String reschedule(CurrentUser user, String bookingRef, long slotId) {
        BookingView b = find(user, bookingRef);
        if (b == null) {
            return "I could not find that booking.";
        }
        checkout.reschedule(b.id(), user.email(), slotId);
        return "Done. Your " + b.title() + " booking has moved.";
    }

    /** Sends a message to the front desk, cut to the length a message may have. */
    public String contactAdmin(CurrentUser user, String message) {
        if (message.isBlank()) {
            return "Tell me what to send to the admin.";
        }
        support.fromAssistant(user, message.substring(0, Math.min(message.length(), MAX_MESSAGE)));
        return "Sent to the admin. The reply will appear under Talk to admin.";
    }

    private List<BookingView> active(CurrentUser user) {
        return bookings.mine(user.email()).stream()
                .filter(b -> BookingStatus.active(b.status()))
                .toList();
    }

    private BookingView find(CurrentUser user, String ref) {
        if (ref == null || ref.length() < 6) {
            return null;
        }
        String wanted = ref.toLowerCase(Locale.ROOT);
        return active(user).stream().filter(b -> b.id().toString().startsWith(wanted)).findFirst().orElse(null);
    }

    private static String shortId(BookingView b) {
        return b.id().toString().substring(0, 8);
    }
}
