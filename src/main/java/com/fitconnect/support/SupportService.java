package com.fitconnect.support;

import com.fitconnect.auth.CurrentUser;
import com.fitconnect.common.RateLimiter;
import com.fitconnect.events.Outbox;
import com.fitconnect.live.InboxChanged;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

/** Passes chat messages between a member and the front desk. Each device keeps its own history. */
@Service
public class SupportService {

    private static final int MESSAGES_PER_MINUTE = 20;

    private final Mailbox mailbox;
    private final Outbox outbox;
    private final RateLimiter limits;
    private final ApplicationEventPublisher events;

    public SupportService(Mailbox mailbox, Outbox outbox, RateLimiter limits, ApplicationEventPublisher events) {
        this.mailbox = mailbox;
        this.outbox = outbox;
        this.limits = limits;
        this.events = events;
    }

    /**
     * Sends a member's message to the desk and returns it, for the sender's device to keep. The limit is here,
     * so every way of writing to the desk shares it.
     *
     * @throws com.fitconnect.common.ApiException if the member sends too fast or too much is still waiting
     */
    public Message fromMember(CurrentUser member, String body) {
        limits.check("support:" + member.id(), MESSAGES_PER_MINUTE);
        Message message = message(member.id(), member.name(), member.email(), false, body);
        mailbox.put(Mailbox.DESK, message);
        events.publishEvent(new InboxChanged(member.email()));
        events.publishEvent(new MemberWrote(member, message));
        return message;
    }

    /**
     * The same, for a message the server sends in the member's name (the assistant). The member's device has
     * not seen it, so a copy is left for it too.
     *
     * @throws com.fitconnect.common.ApiException as {@link #fromMember}
     */
    public void fromAssistant(CurrentUser member, String body) {
        mailbox.put(Mailbox.member(member.id()), fromMember(member, body));
    }

    /**
     * Sends the admin's answer to a member and notifies them. The name and address come from the admin's copy
     * of the conversation, as the server keeps none.
     *
     * @throws com.fitconnect.common.ApiException if too much is still waiting for this member
     */
    @Transactional
    public Message fromAdmin(long userId, String name, String email, String body) {
        Message message = message(userId, name, email, true, body);
        // The notification first: if the mailbox is full, the transaction takes it back.
        outbox.add("ADMIN_REPLIED", UUID.randomUUID(), email, "The gym admin replied to your message");
        mailbox.put(Mailbox.member(userId), message);
        events.publishEvent(new InboxChanged(email));
        return message;
    }

    /**
     * Sends an AI written answer to the member, and a copy to the desk so the admin sees what was said.
     * No notification is sent: the chat itself shows it.
     *
     * @throws com.fitconnect.common.ApiException if too much is still waiting on either side
     */
    public void autoReply(Message question, String body) {
        Message answer = new Message(UUID.randomUUID().toString(), question.userId(), question.name(),
                question.email(), true, body.trim(), OffsetDateTime.now(), true);
        mailbox.put(Mailbox.member(question.userId()), answer);
        mailbox.put(Mailbox.DESK, answer);
        events.publishEvent(new InboxChanged(question.email()));
    }

    /** What is waiting for this member's device. */
    public List<Message> waitingFor(long userId) {
        return mailbox.waiting(Mailbox.member(userId));
    }

    /** What is waiting for the front desk's device. */
    public List<Message> waitingForDesk() {
        return mailbox.waiting(Mailbox.DESK);
    }

    /** The member's device has saved these. */
    public void receivedByMember(long userId, Collection<String> ids) {
        mailbox.received(Mailbox.member(userId), ids);
    }

    /** The front desk's device has saved these. */
    public void receivedByDesk(Collection<String> ids) {
        mailbox.received(Mailbox.DESK, ids);
    }

    private static Message message(long userId, String name, String email, boolean fromAdmin, String body) {
        return new Message(UUID.randomUUID().toString(), userId, name, email, fromAdmin, body.trim(),
                OffsetDateTime.now(), false);
    }
}
