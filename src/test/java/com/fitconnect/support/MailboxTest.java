package com.fitconnect.support;

import com.fitconnect.common.ApiException;
import org.junit.jupiter.api.Test;

import java.time.OffsetDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** A message is held until the other side has it, and not after. */
class MailboxTest {

    private final Mailbox mailbox = new Mailbox();

    private static Message from(long userId, String id) {
        return new Message(id, userId, "Test", "a@example.com", false, "hi", OffsetDateTime.now(), false);
    }

    @Test
    void aMessageStaysUntilTheReaderHasIt() {
        mailbox.put(Mailbox.DESK, from(1, "one"));

        assertThat(mailbox.waiting(Mailbox.DESK)).hasSize(1);
        assertThat(mailbox.waiting(Mailbox.DESK)).hasSize(1);

        mailbox.received(Mailbox.DESK, List.of("one"));

        assertThat(mailbox.waiting(Mailbox.DESK)).isEmpty();
    }

    @Test
    void oneReaderCannotClearAnothersBox() {
        mailbox.put(Mailbox.member(1), from(1, "one"));

        mailbox.received(Mailbox.member(2), List.of("one"));

        assertThat(mailbox.waiting(Mailbox.member(1))).hasSize(1);
    }

    @Test
    void oneMemberCannotFillTheDeskForOthers() {
        for (int i = 0; i < Mailbox.MAX_WAITING; i++) {
            mailbox.put(Mailbox.DESK, from(1, "id" + i));
        }

        assertThatThrownBy(() -> mailbox.put(Mailbox.DESK, from(1, "more"))).isInstanceOf(ApiException.class);
        mailbox.put(Mailbox.DESK, from(2, "other"));
    }
}
