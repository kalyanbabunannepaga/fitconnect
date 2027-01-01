package com.fitconnect;

import com.fitconnect.assistant.ChatCommand;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** What a button sends must be read back as the same command. */
class ChatCommandTest {

    @Test
    void everyCommandReadsBackAsItself() {
        List<ChatCommand> all = List.of(new ChatCommand.Book(7), new ChatCommand.Cancel("1a2b3c4d"),
                new ChatCommand.Cancel("abcdefab"), new ChatCommand.Move("1a2b3c4d", 9),
                new ChatCommand.AskCancel("1a2b3c4d"), new ChatCommand.AskMove("1a2b3c4d"),
                new ChatCommand.TellAdmin("My mat is torn\nin two places"));

        all.forEach(command -> assertThat(ChatCommand.parse(command.text())).contains(command));
    }

    @Test
    void ordinaryTalkIsNotACommand() {
        assertThat(ChatCommand.parse("book me into spin")).isEmpty();
        assertThat(ChatCommand.parse("cancel facade")).isEmpty();
    }
}
