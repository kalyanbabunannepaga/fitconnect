package com.fitconnect.web;

import com.fitconnect.assistant.AssistantEngine.Turn;
import com.fitconnect.assistant.AssistantService;
import com.fitconnect.auth.CurrentUser;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** The chat window. */
@RestController
@RequestMapping("/api/assistant")
public class AssistantController {

    /** A message with what was said before. Everything is limited, because the model is paid by length. */
    public record ChatRequest(@NotBlank @Size(max = 500) String message,
                              @NotNull @Size(max = 12) List<@NotNull @Valid Turn> history) {
    }

    private final AssistantService assistant;

    public AssistantController(AssistantService assistant) {
        this.assistant = assistant;
    }

    /** Answers one chat message. */
    @PostMapping
    public AssistantService.Reply chat(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody ChatRequest request) {
        return assistant.chat(CurrentUser.from(jwt), request.history(), request.message());
    }
}
