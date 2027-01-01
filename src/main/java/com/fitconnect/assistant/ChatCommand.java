package com.fitconnect.assistant;

import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * A command a chat button sends back. This is the one place that says how each is written and read,
 * so a button can never send text that is not understood.
 */
public sealed interface ChatCommand {

    /** The text a button sends for this command. */
    String text();

    /** Hold a seat in a class. */
    record Book(long slotId) implements ChatCommand {
        @Override
        public String text() {
            return "book " + slotId;
        }
    }

    /** Cancel a booking, named by the start of its id. */
    record Cancel(String bookingCode) implements ChatCommand {
        @Override
        public String text() {
            return "cancel " + bookingCode;
        }
    }

    /** Move a booking to another class time. */
    record Move(String bookingCode, long slotId) implements ChatCommand {
        @Override
        public String text() {
            return "move " + bookingCode + " to " + slotId;
        }
    }

    /** Ask "are you sure" before cancelling. */
    record AskCancel(String bookingCode) implements ChatCommand {
        @Override
        public String text() {
            return "ask-cancel " + bookingCode;
        }
    }

    /** Offer the times a booking can move to. */
    record AskMove(String bookingCode) implements ChatCommand {
        @Override
        public String text() {
            return "ask-move " + bookingCode;
        }
    }

    /** Send a message to the front desk. */
    record TellAdmin(String message) implements ChatCommand {
        @Override
        public String text() {
            return "admin: " + message;
        }
    }

    /** The command this message is, or empty if it is ordinary talk. */
    static Optional<ChatCommand> parse(String message) {
        return Grammar.parse(message.trim());
    }

    /** The patterns that read the commands above back. */
    final class Grammar {

        // A booking code has a digit or is exactly 8 long, so a word such as "facade" is not taken for one.
        private static final String CODE = "((?=[0-9a-f-]*\\d)[0-9a-f-]{6,36}|[0-9a-f]{8})";
        private static final Pattern ADMIN = of("admin:\\s*(.+)");
        private static final Pattern BOOK = of("book\\s+#?(\\d{1,12})");
        private static final Pattern CANCEL = of("cancel\\s+" + CODE);
        private static final Pattern MOVE = of("move\\s+" + CODE + "\\s+(?:to\\s+)?#?(\\d{1,12})");
        private static final Pattern ASK_CANCEL = of("ask-cancel\\s+" + CODE);
        private static final Pattern ASK_MOVE = of("ask-move\\s+" + CODE);

        private Grammar() {
        }

        private static Pattern of(String pattern) {
            return Pattern.compile(pattern, Pattern.CASE_INSENSITIVE | Pattern.DOTALL);
        }

        private static Optional<ChatCommand> parse(String text) {
            Matcher match;
            if ((match = ADMIN.matcher(text)).matches()) {
                return Optional.of(new TellAdmin(match.group(1)));
            }
            if ((match = BOOK.matcher(text)).matches()) {
                return Optional.of(new Book(Long.parseLong(match.group(1))));
            }
            if ((match = CANCEL.matcher(text)).matches()) {
                return Optional.of(new Cancel(match.group(1)));
            }
            if ((match = MOVE.matcher(text)).matches()) {
                return Optional.of(new Move(match.group(1), Long.parseLong(match.group(2))));
            }
            if ((match = ASK_CANCEL.matcher(text)).matches()) {
                return Optional.of(new AskCancel(match.group(1)));
            }
            if ((match = ASK_MOVE.matcher(text)).matches()) {
                return Optional.of(new AskMove(match.group(1)));
            }
            return Optional.empty();
        }
    }
}
