package com.fitconnect.assistant;

import com.fitconnect.assistant.AssistantEngine.Answer;
import com.fitconnect.assistant.AssistantEngine.Choice;
import com.fitconnect.assistant.AssistantEngine.Turn;
import com.fitconnect.auth.CurrentUser;
import com.fitconnect.common.RateLimiter;
import com.fitconnect.membership.MembershipService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.List;

/** Decides who may chat and who answers: the language model if there is one, otherwise fixed commands. */
@Service
public class AssistantService {

    private static final Logger log = LoggerFactory.getLogger(AssistantService.class);
    private static final int MESSAGES_PER_MINUTE = 20;

    /** What the chat window shows. The mode says which engine answered. */
    public record Reply(String reply, List<Choice> choices, String mode) {
    }

    private final LlmEngine model;
    private final CommandEngine commands;
    private final RateLimiter limits;
    private final MembershipService memberships;

    public AssistantService(LlmEngine model, CommandEngine commands, RateLimiter limits,
                            MembershipService memberships) {
        this.model = model;
        this.commands = commands;
        this.limits = limits;
        this.memberships = memberships;
    }

    /** The engine that normally answers on this server. */
    public String mode() {
        return model.configured() ? model.mode() : commands.mode();
    }

    /**
     * Answers a chat message. If the model fails, the commands answer instead, so the chat never just breaks.
     *
     * @throws com.fitconnect.common.ApiException if the member has no membership or sends too many messages
     */
    public Reply chat(CurrentUser user, List<Turn> history, String message) {
        limits.check("chat:" + user.id(), MESSAGES_PER_MINUTE);
        if (!user.admin()) {
            memberships.requireActive(user.email());
        }
        // A button tap is an exact command. It must run as shown, so the model never sees it.
        if (model.configured() && !commands.isCommand(message)) {
            try {
                return reply(model, user, history, message);
            } catch (RuntimeException e) {
                log.warn("Language model call failed, using commands", e);
            }
        }
        return reply(commands, user, history, message);
    }

    private static Reply reply(AssistantEngine engine, CurrentUser user, List<Turn> history, String message) {
        Answer answer = engine.reply(user, history, message);
        return new Reply(answer.text(), answer.choices(), engine.mode());
    }
}
