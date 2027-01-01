package com.fitconnect;

import com.fitconnect.assistant.AssistantEngine.Answer;
import com.fitconnect.assistant.LlmEngine;
import com.fitconnect.auth.CurrentUser;
import com.fitconnect.llm.LlmClient;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.when;

/** The model may propose admin changes to the admin only, and never makes them. */
@SpringBootTest(properties = "app.outbox.poll-ms=3600000")
class AdminAssistantTest {

    private static final CurrentUser ADMIN = new CurrentUser(1, "admin@example.com", "Admin", true);
    private static final CurrentUser MEMBER = new CurrentUser(2, "a@example.com", "Test", false);

    @Autowired LlmEngine engine;
    @Autowired JdbcClient db;
    @MockitoBean LlmClient model;

    private void modelCalls(String tool, String arguments) {
        ObjectMapper json = new ObjectMapper();
        JsonNode call = json.createObjectNode().set("tool_calls", json.createArrayNode().add(json.createObjectNode()
                .put("id", "1").set("function", json.createObjectNode().put("name", tool)
                        .put("arguments", arguments))));
        when(model.chat(anyList(), anyList())).thenReturn(call,
                json.createObjectNode().put("content", "I cannot do that."));
    }

    private int classesNamed(String title) {
        return db.sql("select count(*) from class_session where title = ?").param(title).query(Integer.class).single();
    }

    @Test
    void anAdminGetsAButtonAndNothingChangesYet() {
        modelCalls("add_class", """
                {"title": "Proposed Only", "trainer": "Asha", "starts_at": "2099-01-01T18:00", "capacity": 12}""");

        Answer answer = engine.reply(ADMIN, List.of(), "add a class");

        assertThat(answer.choices().getFirst().action().type()).isEqualTo("add_class");
        assertThat(answer.choices().getFirst().action().startsAt()).isEqualTo("2099-01-01T18:00+05:30");
        assertThat(classesNamed("Proposed Only")).isZero();
    }

    @Test
    void aMemberIsNeverOfferedAnAdminChange() {
        modelCalls("block_member", "{\"member\": \"someone@example.com\"}");

        Answer answer = engine.reply(MEMBER, List.of(), "block someone");

        assertThat(answer.choices()).isEmpty();
    }
}
