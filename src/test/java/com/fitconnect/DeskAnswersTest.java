package com.fitconnect;

import com.fitconnect.auth.CurrentUser;
import com.fitconnect.llm.LlmClient;
import com.fitconnect.support.Message;
import com.fitconnect.support.SupportService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Every front desk message gets an AI answer that both sides see, and answering changes nothing. */
@SpringBootTest(properties = "app.outbox.poll-ms=3600000")
class DeskAnswersTest {

    private static final int WAIT = 5000;

    @Autowired SupportService support;
    @MockitoBean LlmClient model;

    private final ObjectMapper json = new ObjectMapper();

    private static CurrentUser member(long id) {
        return new CurrentUser(id, "desk" + id + "@example.com", "Test", false);
    }

    private List<Message> waitForReplies(long userId) throws InterruptedException {
        for (int i = 0; i < 100 && support.waitingFor(userId).isEmpty(); i++) {
            Thread.sleep(50);
        }
        return support.waitingFor(userId);
    }

    @Test
    void bothSidesGetTheAnswerMarkedAsAutomatic() throws Exception {
        when(model.configured()).thenReturn(true);
        when(model.chat(anyList(), anyList())).thenReturn(json.createObjectNode().put("content", "At 7."));

        support.fromMember(member(9001), "When is the class?");

        assertThat(waitForReplies(9001)).singleElement()
                .matches(m -> m.automatic() && m.fromAdmin() && m.body().equals("At 7."));
        assertThat(support.waitingForDesk()).anyMatch(m -> m.userId() == 9001 && m.automatic());
    }

    @Test
    void aChangeTheModelAsksForIsNotOfferedOrMade() throws Exception {
        when(model.configured()).thenReturn(true);
        JsonNode call = json.createObjectNode().set("tool_calls", json.createArrayNode().add(json.createObjectNode()
                .put("id", "1").set("function", json.createObjectNode().put("name", "book_slot")
                        .put("arguments", "{\"slot_id\": 1}"))));
        when(model.chat(anyList(), anyList()))
                .thenReturn(call, json.createObjectNode().put("content", "Please book under the timetable."));

        support.fromMember(member(9002), "Book me in");

        assertThat(waitForReplies(9002)).singleElement()
                .matches(m -> m.body().equals("Please book under the timetable."));
    }

    @Test
    void aFailingModelLeavesTheMessageForTheAdmin() throws Exception {
        when(model.configured()).thenReturn(true);
        when(model.chat(anyList(), anyList())).thenThrow(new IllegalStateException("down"));

        support.fromMember(member(9003), "Hello?");

        verify(model, timeout(WAIT)).chat(anyList(), anyList());
        assertThat(support.waitingFor(9003)).isEmpty();
        assertThat(support.waitingForDesk()).anyMatch(m -> m.userId() == 9003 && !m.automatic());
    }
}
