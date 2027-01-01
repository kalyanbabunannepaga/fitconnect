package com.fitconnect.assistant;

import com.fitconnect.auth.CurrentUser;
import com.fasterxml.jackson.databind.JsonNode;

import java.util.List;
import java.util.Map;
import java.util.Optional;

/** What the language model may do for one kind of user. The conversation itself is run by {@link LlmEngine}. */
interface ModelTools {

    /** What the model is told it is. */
    String instructions();

    /** The tools it is offered, in the chat API's form. */
    List<Object> list();

    /** The question and button to show, if this call asks for a change. A change is never made here. */
    Optional<AssistantEngine.Answer> proposal(CurrentUser user, String name, JsonNode arguments);

    /** Looks something up for the model, or says why the call cannot be proposed. */
    String run(CurrentUser user, String name, JsonNode arguments);

    /** One tool in the chat API's form. Every property is optional to the API, so calls are checked here. */
    static Object tool(String name, String description, Map<String, Object> properties) {
        return Map.of("type", "function", "function", Map.of("name", name, "description", description,
                "parameters", Map.of("type", "object", "properties", properties)));
    }
}
