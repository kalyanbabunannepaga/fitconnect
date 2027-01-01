package com.fitconnect.assistant;

import com.fitconnect.auth.CurrentUser;
import com.fitconnect.booking.BookingService;
import com.fitconnect.membership.MembershipService;
import com.fitconnect.common.ApiException;
import com.fitconnect.common.IndiaTime;
import org.springframework.stereotype.Component;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Function;
import java.util.regex.Pattern;

/** Keyword commands. This is not AI; it is what runs until a language model is configured. */
@Component
public class CommandEngine implements AssistantEngine {

    static final Choice TODAY = new Choice("Classes today", "classes today");
    static final Choice TOMORROW = new Choice("Tomorrow", "classes tomorrow");
    static final Choice MINE = new Choice("My bookings", "my bookings");
    static final Choice PRICE = new Choice("Prices", "price");
    static final Choice DESK = new Choice("Message the front desk", "@messages");

    private static final List<String> CLASSES =
            List.of("morning yoga", "evening yoga", "yoga", "strength", "spin", "hiit");

    private final AssistantTools tools;

    public CommandEngine(AssistantTools tools) {
        this.tools = tools;
    }

    /** Whether the text is an exact command, such as the one a button sends. */
    public boolean isCommand(String message) {
        return ChatCommand.parse(message).isPresent();
    }

    @Override
    public String mode() {
        return "commands";
    }

    @Override
    public Answer reply(CurrentUser user, List<Turn> history, String message) {
        String text = message.trim();
        try {
            return ChatCommand.parse(text).map(command -> run(user, command))
                    .orElseGet(() -> understand(user, text.toLowerCase(Locale.ROOT)));
        } catch (ApiException e) {
            return Answer.of(e.getMessage(), MINE, TODAY);
        }
    }

    // The switch covers every command, so adding one does not compile until it is handled here.
    private Answer run(CurrentUser user, ChatCommand command) {
        return switch (command) {
            case ChatCommand.TellAdmin tell -> Answer.of(tools.contactAdmin(user, tell.message()),
                    new Choice("Open the conversation", "@messages"));
            case ChatCommand.Book book -> Answer.of(tools.book(user, book.slotId()),
                    new Choice("Pay now", "@bookings"));
            case ChatCommand.AskCancel ask -> askCancel(user, ask.bookingCode());
            case ChatCommand.AskMove ask -> askMove(user, ask.bookingCode());
            case ChatCommand.Cancel cancel -> Answer.of(tools.cancel(user, cancel.bookingCode()), MINE);
            case ChatCommand.Move move ->
                    Answer.of(tools.reschedule(user, move.bookingCode(), move.slotId()), MINE);
        };
    }

    private Answer askMove(CurrentUser user, String bookingCode) {
        List<Choice> times = tools.moveChoices(user, bookingCode);
        return new Answer(times.isEmpty() ? "There is no other time open for that class."
                : "Pick the new time:", times);
    }

    private Answer askCancel(CurrentUser user, String bookingCode) {
        String booking = tools.describe(user, bookingCode);
        return booking == null ? Answer.of("I could not find that booking.", MINE)
                : Answer.of("Cancel " + booking + "?",

                        new Choice("Yes, cancel it", new ChatCommand.Cancel(bookingCode).text()),
                        new Choice("Keep it", "my bookings"));
    }

    /** Picks out what the member means from an everyday sentence. It never books or cancels by itself. */
    private Answer understand(CurrentUser user, String text) {
        String wanted = CLASSES.stream().filter(text::contains).findFirst().orElse("");
        LocalDate day = day(text);
        if (has(text, "cancel")) {
            return pick(user, "Which one should I cancel?", "Cancel", ChatCommand.AskCancel::new);
        }
        if (has(text, "reschedule|move|change|shift")) {
            return pick(user, "Which booking should I move?", "Move", ChatCommand.AskMove::new);
        }
        if (has(text, "my booking|my bookings|my class|my classes|booked")) {
            List<Choice> choices = new ArrayList<>(tools.bookingChoices(user, "Move", ChatCommand.AskMove::new));
            choices.addAll(tools.bookingChoices(user, "Cancel", ChatCommand.AskCancel::new));
            return choices.isEmpty() ? Answer.of("You have no bookings yet.", TODAY, TOMORROW)
                    : new Answer(tools.myBookings(user).replaceAll("(?m)^[0-9a-f]{8} ", ""), choices);
        }
        if (has(text, "price|prices|cost|fee|fees|membership|subscription|subscribe|trial|how much")) {
            return Answer.of(prices(),
                    new Choice("See membership", "@membership"), TODAY);
        }
        if (!wanted.isEmpty() || day != null
                || has(text, "book|slot|slots|class|classes|schedule|timing|timings|timetable|available")) {
            List<Choice> open = tools.slotChoices(wanted, day);
            if (!open.isEmpty()) {
                return new Answer("Tap a class to hold your seat:", open);
            }
            List<Choice> next = tools.slotChoices(wanted, null);
            return next.isEmpty() ? Answer.of("No open classes match that.", TODAY, DESK)
                    : new Answer("Nothing open then. These are next:", next);
        }
        if (has(text, "hi|hello|hey")) {
            return Answer.of("Hi! What would you like to do?", TODAY, TOMORROW, MINE, PRICE);
        }
        if (has(text, "admin|human|person|complaint|refund")) {
            return Answer.of("The front desk can help with that.", DESK);
        }
        return Answer.of("I can't answer that one. I can find classes and manage your bookings, "
                + "or you can ask the front desk.", TODAY, MINE, PRICE, DESK);
    }

    private static String prices() {
        return "New members get %d days free. Membership is ₹%d for %d days, and each class is ₹%d.".formatted(
                MembershipService.TRIAL_DAYS, MembershipService.PRICE_PAISE / 100, MembershipService.DAYS,
                BookingService.PRICE_PAISE / 100);
    }

    private Answer pick(CurrentUser user, String question, String verb,
                        Function<String, ChatCommand> command) {
        List<Choice> mine = tools.bookingChoices(user, verb, command);
        return mine.isEmpty() ? Answer.of("You have no active bookings.", TODAY, TOMORROW)
                : new Answer(question, mine);
    }

    private static boolean has(String text, String words) {
        return Pattern.compile("\\b(" + words + ")\\b").matcher(text).find();
    }

    private static LocalDate day(String text) {
        LocalDate today = IndiaTime.today();
        if (has(text, "today|tonight")) {
            return today;
        }
        if (has(text, "tomorrow")) {
            return today.plusDays(1);
        }
        for (DayOfWeek weekday : DayOfWeek.values()) {
            if (text.contains(weekday.name().toLowerCase(Locale.ROOT))) {
                return today.with(TemporalAdjusters.nextOrSame(weekday));
            }
        }
        return null;
    }
}
