package com.fitconnect.assistant;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fitconnect.auth.CurrentUser;
import com.fitconnect.common.ApiException;
import com.fitconnect.common.IndiaTime;
import com.fitconnect.llm.LlmClient;
import com.fitconnect.llm.ModelText;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Map;

/**
 * A language model with tool calling. The model can read, but it cannot book, move, cancel or write to the
 * admin. When it asks to, the member gets a Confirm button, and only that tap runs the change (as an exact
 * command, without the model). So a confused or tricked model cannot change anything.
 */
@Component
public class LlmEngine implements AssistantEngine {

    /** The Confirm button sends the whole message back as a chat message, which may have 500 characters. */
    private static final int MAX_ROUNDS = 5;

    private final ObjectMapper json;
    private final LlmClient model;
    private final ModelTools members;
    private final ModelTools admins;

    LlmEngine(ObjectMapper json, LlmClient model, MemberModelTools members, AdminModelTools admins) {
        this.json = json;
        this.model = model;
        this.members = members;
        this.admins = admins;
    }

    /** False until a key and a model name are set. */
    public boolean configured() {
        return model.configured();
    }

    @Override
    public String mode() {
        return "ai";
    }

    @Override
    public Answer reply(CurrentUser user, List<Turn> history, String message) {
        return answer(user.admin() ? admins : members, user, history, message);
    }

    /** Runs one conversation in which the model may use only these tools. */
    Answer answer(ModelTools tools, CurrentUser user, List<Turn> history, String message) {
        List<Object> messages = conversation(tools, history, message);
        for (int round = 0; round < MAX_ROUNDS; round++) {
            JsonNode answer = model.chat(messages, tools.list());
            JsonNode calls = answer.path("tool_calls");
            if (!calls.isArray() || calls.isEmpty()) {
                return Answer.of(ModelText.clean(answer.path("content").asText("Sorry, I have no answer.")));
            }
            // The calls go back exactly as they came: some providers keep their own fields in them.
            messages.add(Map.of("role", "assistant", "content", answer.path("content").asText(""),
                    "tool_calls", calls));
            for (JsonNode call : calls) {
                String name = call.path("function").path("name").asText();
                String result;
                try {
                    JsonNode arguments = json.readTree(call.path("function").path("arguments").asText("{}"));
                    Optional<Answer> proposal = tools.proposal(user, name, arguments);
                    if (proposal.isPresent()) {
                        return proposal.get();
                    }
                    result = tools.run(user, name, arguments);
                } catch (ApiException e) {
                    result = e.getMessage();
                } catch (DateTimeParseException e) {
                    result = "The date must look like 2027-01-31";
                } catch (IOException e) {
                    result = "Could not read the tool arguments";
                }
                messages.add(Map.of("role", "tool", "tool_call_id", call.path("id").asText(), "content", result));
            }
        }
        return Answer.of("That took too many steps. Please ask in a simpler way.");
    }

    private static List<Object> conversation(ModelTools tools, List<Turn> history, String message) {
        LocalDate today = IndiaTime.today();
        List<Object> messages = new ArrayList<>();
        messages.add(Map.of("role", "system", "content", tools.instructions() + " Today is " + today.getDayOfWeek()
                + " " + today + ". Write plain text, no markdown."));
        for (Turn turn : history) {
            messages.add(Map.of("role", "assistant".equals(turn.role()) ? "assistant" : "user",
                    "content", turn.text()));
        }
        messages.add(Map.of("role", "user", "content", message));
        return messages;
    }
}
