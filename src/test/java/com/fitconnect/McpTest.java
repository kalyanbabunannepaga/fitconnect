package com.fitconnect;

import com.fitconnect.membership.MembershipService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.util.UUID;

import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** AI apps get the same rules as the website. */
@SpringBootTest(properties = "app.outbox.poll-ms=3600000")
@AutoConfigureMockMvc
class McpTest {

    @Autowired MockMvc mvc;
    @Autowired MembershipService memberships;
    @Autowired JdbcClient db;

    private final String email = UUID.randomUUID() + "@example.com";

    @Test
    void anAiAppNeedsALogin() throws Exception {
        mvc.perform(post("/mcp").contentType(MediaType.APPLICATION_JSON)
                        .accept(MediaType.APPLICATION_JSON, MediaType.TEXT_EVENT_STREAM)
                        .content("{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"tools/list\"}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void offersTheGymActions() throws Exception {
        rpc("{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"tools/list\"}")
                .andExpect(jsonPath("$.result.tools[*].name").value(containsInAnyOrder(
                        "list_classes", "my_bookings", "book_class", "reschedule_booking", "cancel_booking")));
    }

    @Test
    void bookingFollowsTheGymRulesAndAsksFirst() throws Exception {
        long slot = db.sql("""
                insert into class_session (title, trainer, starts_at, capacity, demo)
                values ('McpYoga', 'm', now() + interval '1 day', 5, true) returning id""")
                .query(Long.class).single();

        // Not a member yet, so the same rule as the website refuses the booking.
        call("book_class", "{\"slotId\":" + slot + ",\"confirmed\":true}")
                .andExpect(jsonPath("$.result.isError").value(true));

        memberships.startTrial(email);
        call("book_class", "{\"slotId\":" + slot + ",\"confirmed\":false}")
                .andExpect(jsonPath("$.result.content[0].text").value(containsString("Nothing booked")));
        call("book_class", "{\"slotId\":" + slot + ",\"confirmed\":true}")
                .andExpect(jsonPath("$.result.content[0].text").value(containsString("held")));
        call("my_bookings", "{}")
                .andExpect(jsonPath("$.result.content[0].text").value(containsString("McpYoga")));
    }

    private ResultActions call(String tool, String arguments) throws Exception {
        return rpc("{\"jsonrpc\":\"2.0\",\"id\":2,\"method\":\"tools/call\",\"params\":{\"name\":\""
                + tool + "\",\"arguments\":" + arguments + "}}");
    }

    private ResultActions rpc(String body) throws Exception {
        return mvc.perform(post("/mcp").contentType(MediaType.APPLICATION_JSON)
                        .accept(MediaType.APPLICATION_JSON, MediaType.TEXT_EVENT_STREAM)
                        .content(body)
                        .with(jwt().jwt(token -> token.subject("4242").claim("email", email)
                                .claim("name", "Test Member").claim("role", "MEMBER"))))
                .andExpect(status().isOk());
    }
}
