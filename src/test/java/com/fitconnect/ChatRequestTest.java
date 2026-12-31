package com.fitconnect;

import com.fitconnect.assistant.AssistantEngine.Turn;
import com.fitconnect.web.AssistantController.ChatRequest;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** Everything in a chat request may be sent to a model that is paid by length, so all of it has a limit. */
class ChatRequestTest {

    private final Validator validator = Validation.buildDefaultValidatorFactory().getValidator();

    @Test
    void anOrdinaryChatIsAccepted() {
        assertThat(accepted("hello", List.of(new Turn("assistant", "x".repeat(4000))))).isTrue();
    }

    @Test
    void anOverLongOrEmptyHistoryLineIsRefused() {
        assertThat(accepted("hello", List.of(new Turn("user", "x".repeat(4001))))).isFalse();
        assertThat(accepted("hello", List.of(new Turn("user", null)))).isFalse();
        assertThat(accepted("hello", Arrays.asList((Turn) null))).isFalse();
    }

    @Test
    void tooManyLinesOrTooLongAMessageIsRefused() {
        assertThat(accepted("hello", Collections.nCopies(13, new Turn("user", "hi")))).isFalse();
        assertThat(accepted("x".repeat(501), List.of())).isFalse();
    }

    private boolean accepted(String message, List<Turn> history) {
        return validator.validate(new ChatRequest(message, history)).isEmpty();
    }
}
