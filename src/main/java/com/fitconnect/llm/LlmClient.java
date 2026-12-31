package com.fitconnect.llm;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.io.IOException;
import java.time.Duration;
import java.util.List;
import java.util.Map;

/**
 * Calls a language model over the OpenAI-compatible chat API. It knows nothing about the gym.
 * A slow, broken or refusing model shows up as a RuntimeException, so callers need a way to go on without it.
 */
@Component
public class LlmClient {

    private final ObjectMapper json;
    private final String apiKey;
    private final String model;
    private final RestClient http;

    public LlmClient(ObjectMapper json,
                     @Value("${app.llm.api-key}") String apiKey,
                     @Value("${app.llm.base-url}") String baseUrl,
                     @Value("${app.llm.model}") String model) {
        this.json = json;
        this.apiKey = apiKey;
        this.model = model;
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(5));
        factory.setReadTimeout(Duration.ofSeconds(30));
        this.http = RestClient.builder().requestFactory(factory).baseUrl(baseUrl).build();
    }

    /** False until a key and a model name are set. Nothing may be asked before that. */
    public boolean configured() {
        return !apiKey.isBlank() && !model.isBlank();
    }

    /** Continues a conversation. The answer is the model's message: text, or the tools it wants to call. */
    public JsonNode chat(List<Object> messages, List<Object> tools) {
        return send(Map.of("model", model, "messages", messages, "tools", tools));
    }

    /**
     * One question with a JSON answer and no tools, so the model has nothing it can change.
     *
     * @throws IOException if the answer is not JSON
     */
    public JsonNode askJson(String system, String question) throws IOException {
        JsonNode message = send(Map.of("model", model, "response_format", Map.of("type", "json_object"),
                "messages", List.of(Map.of("role", "system", "content", system),
                        Map.of("role", "user", "content", question))));
        return json.readTree(message.path("content").asText("{}"));
    }

    private JsonNode send(Map<String, Object> request) {
        JsonNode response = http.post().uri("/chat/completions")
                .header("Authorization", "Bearer " + apiKey)
                .body(request)
                .retrieve().body(JsonNode.class);
        if (response == null) {
            throw new IllegalStateException("The language model sent an empty reply");
        }
        return response.path("choices").path(0).path("message");
    }
}
