package com.fitconnect.assistant;

import com.fitconnect.auth.CurrentUser;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

/** Something that can answer a member's chat message: a language model, or fixed commands. */
public interface AssistantEngine {

    /** One earlier message. The length is limited because all of it is sent to the model, which costs money. */
    record Turn(String role, @NotNull @Size(max = 4000) String text) {
    }

    /** A button under a reply. Tapping it sends {@code send}; a value starting with "@" opens that page. */
    record Choice(String label, String send, AdminAction action) {
        /** A button that only sends text. */
        public Choice(String label, String send) {
            this(label, send, null);
        }
    }

    /** A reply and the buttons under it. */
    record Answer(String text, List<Choice> choices) {

        /** A reply with any number of buttons, or none. */
        public static Answer of(String text, Choice... choices) {
            return new Answer(text, List.of(choices));
        }
    }

    /** The name the page shows for this kind of assistant. */
    String mode();

    /** Answers one message. A refusal by the gym's rules is part of the answer, not an exception. */
    Answer reply(CurrentUser user, List<Turn> history, String message);
}
