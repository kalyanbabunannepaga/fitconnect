package com.fitconnect.assistant;

import com.fitconnect.support.MemberWrote;
import com.fitconnect.support.SupportService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Answers every message to the front desk with the language model. Without a model, or when it fails, nothing is
 * sent and the message waits for the admin. How often it runs is bounded by the limit on sending messages.
 */
@Component
class DeskAnswers {

    private static final Logger log = LoggerFactory.getLogger(DeskAnswers.class);
    private static final int MAX_LENGTH = 1000;

    private final LlmEngine engine;
    private final DeskModelTools tools;
    private final SupportService support;

    DeskAnswers(LlmEngine engine, DeskModelTools tools, SupportService support) {
        this.engine = engine;
        this.tools = tools;
        this.support = support;
    }

    /** Answers on its own thread, so the member's send does not wait for the model. */
    @EventListener
    public void on(MemberWrote wrote) {
        if (engine.configured()) {
            Thread.startVirtualThread(() -> answer(wrote));
        }
    }

    private void answer(MemberWrote wrote) {
        try {
            String text = engine.answer(tools, wrote.member(), List.of(), wrote.message().body()).text();
            if (!text.isBlank()) {
                support.autoReply(wrote.message(), text.substring(0, Math.min(text.length(), MAX_LENGTH)));
            }
        } catch (RuntimeException e) {
            log.warn("No automatic answer for a front desk message", e);
        }
    }
}
