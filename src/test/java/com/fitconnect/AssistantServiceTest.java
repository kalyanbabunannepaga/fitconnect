package com.fitconnect;

import com.fitconnect.assistant.AssistantEngine.Answer;
import com.fitconnect.assistant.AssistantService;
import com.fitconnect.assistant.CommandEngine;
import com.fitconnect.assistant.LlmEngine;
import com.fitconnect.auth.CurrentUser;
import com.fitconnect.common.RateLimiter;
import com.fitconnect.membership.MembershipService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Who answers a chat message. */
class AssistantServiceTest {

    private final LlmEngine model = mock(LlmEngine.class);
    private final CommandEngine commands = mock(CommandEngine.class);
    private final MembershipService memberships = mock(MembershipService.class);
    private final AssistantService assistant =
            new AssistantService(model, commands, new RateLimiter(), memberships);
    private final CurrentUser member = new CurrentUser(1, "a@example.com", "Test", false);

    @BeforeEach
    void bothEnginesWork() {
        when(model.configured()).thenReturn(true);
        when(model.mode()).thenReturn("ai");
        when(commands.mode()).thenReturn("commands");
        when(commands.reply(any(), any(), anyString())).thenReturn(Answer.of("from commands"));
    }

    @Test
    void commandsAnswerWhenTheModelFails() {
        when(model.reply(any(), any(), anyString())).thenThrow(new IllegalStateException("model is down"));

        AssistantService.Reply reply = assistant.chat(member, List.of(), "hello");

        assertThat(reply.mode()).isEqualTo("commands");
        assertThat(reply.reply()).isEqualTo("from commands");
    }

    @Test
    void aButtonTapNeverReachesTheModel() {
        when(commands.isCommand("book 7")).thenReturn(true);

        assistant.chat(member, List.of(), "book 7");

        verify(model, never()).reply(any(), any(), anyString());
    }

    @Test
    void onlyTheAdminChatsWithoutAMembership() {
        when(commands.isCommand(anyString())).thenReturn(true);

        assistant.chat(new CurrentUser(2, "admin@example.com", "Admin", true), List.of(), "hello");
        verify(memberships, never()).requireActive(anyString());

        assistant.chat(member, List.of(), "hello");
        verify(memberships).requireActive(member.email());
    }
}
