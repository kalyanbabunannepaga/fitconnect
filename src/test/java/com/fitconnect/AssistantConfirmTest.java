package com.fitconnect;

import com.fitconnect.assistant.AssistantEngine;
import com.fitconnect.assistant.CommandEngine;
import com.fitconnect.assistant.LlmEngine;
import com.fitconnect.auth.CurrentUser;
import com.fitconnect.llm.ModelText;
import com.fitconnect.membership.MembershipService;
import com.fitconnect.support.SupportService;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** A stand-in language model asks for a change. Nothing may change until the member confirms. */
@SpringBootTest(properties = {"app.outbox.poll-ms=3600000", "app.llm.api-key=test", "app.llm.model=test"})
class AssistantConfirmTest {

    private static final HttpServer MODEL = startModel();
    private static volatile String toolCall;

    @Autowired LlmEngine llm;
    @Autowired CommandEngine commands;
    @Autowired MembershipService memberships;
    @Autowired SupportService support;
    @Autowired JdbcClient db;

    @DynamicPropertySource
    static void useStandInModel(DynamicPropertyRegistry registry) {
        registry.add("app.llm.base-url", () -> "http://localhost:" + MODEL.getAddress().getPort());
    }

    @AfterAll
    static void stopModel() {
        MODEL.stop(0);
    }

    @Test
    void theModelCanOnlyProposeAChange() {
        String email = UUID.randomUUID() + "@example.com";
        CurrentUser member = new CurrentUser(4343, email, "Test Member", false);
        memberships.startTrial(email);
        long slot = db.sql("""
                insert into class_session (title, trainer, starts_at, capacity)
                values ('ConfirmSpin', 'm', now() + interval '1 day', 5) returning id""")
                .query(Long.class).single();
        toolCall = toolCall("book_slot", "{\\\"slot_id\\\":%d}".formatted(slot));

        AssistantEngine.Answer proposal = llm.reply(member, List.of(), "book me into spin");

        assertEquals("book " + slot, proposal.choices().get(0).send());
        assertEquals(0, bookingsOf(email));

        commands.reply(member, List.of(), proposal.choices().get(0).send());

        assertEquals(1, bookingsOf(email));
    }

    @Test
    void internalNumbersAreNotShown() {
        assertEquals("HIIT Burn – 19:00 (15 seats left)", ModelText.clean("#7 HIIT Burn – 19:00 (15 seats left)"));
        assertEquals("- HIIT Burn, 31 Dec 2026", ModelText.clean("- **e5c3be0e** – HIIT Burn, 31 Dec 2026"));
    }

    @Test
    void theModelCannotWriteToTheAdminByItself() {
        CurrentUser member = new CurrentUser(ThreadLocalRandom.current().nextLong(1_000_000, Long.MAX_VALUE),
                UUID.randomUUID() + "@example.com", "Test Member", false);
        toolCall = toolCall("contact_admin", "{\\\"message\\\":\\\"My mat is torn\\\"}");

        AssistantEngine.Answer proposal = llm.reply(member, List.of(), "tell the admin my mat is torn");

        AssistantEngine.Choice confirm = proposal.choices().get(0);
        assertEquals("admin: My mat is torn", confirm.send());
        assertTrue(proposal.text().contains("My mat is torn"), "the member must see what will be sent");
        assertTrue(commands.isCommand(confirm.send()), "the tap must not go back to the model");
        assertEquals(0, support.waitingFor(member.id()).size());

        commands.reply(member, List.of(), confirm.send());

        assertEquals("My mat is torn", support.waitingFor(member.id()).get(0).body());
    }

    @Test
    void onlyExactCommandsSkipTheModel() {
        assertTrue(commands.isCommand("book 7"));
        assertFalse(commands.isCommand("book me into spin"));
        assertFalse(commands.isCommand("admin of this gym, who is it?"));
    }

    private int bookingsOf(String email) {
        return db.sql("select count(*) from booking where member_email = ?")
                .param(email).query(Integer.class).single();
    }

    /** A model's reply that asks for one tool. The arguments are JSON inside a JSON string. */
    private static String toolCall(String name, String escapedArguments) {
        return """
                {"choices":[{"message":{"role":"assistant","content":"","tool_calls":[{"id":"1",
                "type":"function","function":{"name":"%s","arguments":"%s"}}]}}]}""".formatted(name, escapedArguments);
    }

    private static HttpServer startModel() {
        try {
            HttpServer server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
            server.createContext("/chat/completions", exchange -> {
                exchange.getRequestBody().readAllBytes();
                byte[] reply = toolCall.getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().set("Content-Type", "application/json");
                exchange.sendResponseHeaders(200, reply.length);
                try (OutputStream out = exchange.getResponseBody()) {
                    out.write(reply);
                }
            });
            server.start();
            return server;
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }
}
