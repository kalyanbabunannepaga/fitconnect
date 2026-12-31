package com.fitconnect.assistant;

import com.fitconnect.auth.CurrentUser;
import com.fitconnect.common.ApiException;
import com.fitconnect.common.IndiaTime;
import org.springframework.stereotype.Component;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Keyword commands. This is not AI; it is what runs until a language model is configured. */
@Component
public class CommandEngine implements AssistantEngine {

    private static final Pattern BOOK = Pattern.compile("^book\\s+#?(\\d{1,12})$", Pattern.CASE_INSENSITIVE);
    private static final Pattern CANCEL = Pattern.compile("^cancel\\s+(?=[0-9a-f-]*\\d)([0-9a-f-]{6,36})$",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern MOVE =
            Pattern.compile("^move\\s+([0-9a-f-]{6,36})\\s+(?:to\\s+)?#?(\\d{1,12})$", Pattern.CASE_INSENSITIVE);
    /** Needs the colon, so a question about the admin is not sent to them by accident. */
    private static final Pattern ADMIN = Pattern.compile("^admin:\\s*(.+)$",
            Pattern.CASE_INSENSITIVE | Pattern.DOTALL);
    private static final Pattern ASK_CANCEL = Pattern.compile("^ask-cancel\\s+([0-9a-f-]{6,36})$");
    private static final Pattern ASK_MOVE = Pattern.compile("^ask-move\\s+([0-9a-f-]{6,36})$");

    private static final List<Pattern> EXACT = List.of(ADMIN, BOOK, ASK_CANCEL, ASK_MOVE, CANCEL, MOVE);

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

    /** Whether this is an exact command, as the buttons send, and not an everyday sentence. */
    public boolean isCommand(String message) {
        String text = message.trim();
        return EXACT.stream().anyMatch(pattern -> pattern.matcher(text).matches());
    }

    @Override
    public String mode() {
        return "commands";
    }

    @Override
    public Answer reply(CurrentUser user, List<Turn> history, String message) {
        String text = message.trim();
        try {
            Answer answer = run(user, text);
            return answer != null ? answer : understand(user, text.toLowerCase(Locale.ROOT));
        } catch (ApiException e) {
            return Answer.of(e.getMessage(), MINE, TODAY);
        }
    }

    /** Runs an exact command, or returns null if this is not one. */
    private Answer run(CurrentUser user, String text) {
        Matcher admin = ADMIN.matcher(text);
        if (admin.matches()) {
            return Answer.of(tools.contactAdmin(user, admin.group(1)),
                    new Choice("Open the conversation", "@messages"));
        }
        Matcher book = BOOK.matcher(text);
        if (book.matches()) {
            return Answer.of(tools.book(user, Long.parseLong(book.group(1))), new Choice("Pay now", "@bookings"));
        }
        Matcher askCancel = ASK_CANCEL.matcher(text);
        if (askCancel.matches()) {
            return askCancel(user, askCancel.group(1));
        }
        Matcher askMove = ASK_MOVE.matcher(text);
        if (askMove.matches()) {
            List<Choice> times = tools.moveChoices(user, askMove.group(1));
            return new Answer(times.isEmpty() ? "There is no other time open for that class."
                    : "Pick the new time:", times);
        }
        Matcher cancel = CANCEL.matcher(text);
        if (cancel.matches()) {
            return Answer.of(tools.cancel(user, cancel.group(1)), MINE);
        }
        Matcher move = MOVE.matcher(text);
        if (move.matches()) {
            return Answer.of(tools.reschedule(user, move.group(1), Long.parseLong(move.group(2))), MINE);
        }
        return null;
    }

    private Answer askCancel(CurrentUser user, String bookingCode) {
        String booking = tools.describe(user, bookingCode);
        return booking == null ? Answer.of("I could not find that booking.", MINE)
                : Answer.of("Cancel " + booking + "?",
                new Choice("Yes, cancel it", "cancel " + bookingCode), new Choice("Keep it", "my bookings"));
    }

    /** Picks out what the member means from an everyday sentence. It never books or cancels by itself. */
    private Answer understand(CurrentUser user, String text) {
        String wanted = CLASSES.stream().filter(text::contains).findFirst().orElse("");
        LocalDate day = day(text);
        if (has(text, "cancel")) {
            return pick(user, "Which one should I cancel?", "Cancel", "ask-cancel ");
        }
        if (has(text, "reschedule|move|change|shift")) {
            return pick(user, "Which booking should I move?", "Move", "ask-move ");
        }
        if (has(text, "my booking|my bookings|my class|my classes|booked")) {
            List<Choice> choices = new ArrayList<>(tools.bookingChoices(user, "Move", "ask-move "));
            choices.addAll(tools.bookingChoices(user, "Cancel", "ask-cancel "));
            return choices.isEmpty() ? Answer.of("You have no bookings yet.", TODAY, TOMORROW)
                    : new Answer(tools.myBookings(user).replaceAll("(?m)^[0-9a-f]{8} ", ""), choices);
        }
        if (has(text, "price|prices|cost|fee|fees|membership|subscription|subscribe|trial|how much")) {
            return Answer.of("New members get 7 days free. Membership is ₹999 for 30 days, and each class is ₹299.",
                    new Choice("See membership", "@membership"), TODAY);
        }
        if (!wanted.isEmpty() || day != null
                || has(text, "book|slot|slots|class|classes|schedule|timing|timings|timetable|available")) {
            List<Choice> open = tools.slotChoices(wanted, day, "book ");
            if (!open.isEmpty()) {
                return new Answer("Tap a class to hold your seat:", open);
            }
            List<Choice> next = tools.slotChoices(wanted, null, "book ");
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

    private Answer pick(CurrentUser user, String question, String verb, String command) {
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
