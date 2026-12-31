package com.fitconnect.support;

import com.fitconnect.auth.CurrentUser;
import com.fitconnect.common.ApiException;
import com.fitconnect.common.RateLimiter;
import com.fitconnect.events.Outbox;
import com.fitconnect.live.InboxChanged;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

/** The conversation between a member and the front desk. */
@Service
public class SupportService {

    private static final int MESSAGES_PER_MINUTE = 20;

    /** One line of a conversation. */
    public record Message(long id, boolean fromAdmin, String body, OffsetDateTime createdAt) {
    }

    /** One member's conversation in the admin's list. Waiting means the member wrote last. */
    public record Thread(long userId, String name, String email, String lastMessage, boolean waiting) {
    }

    private record Member(String name, String email) {
    }

    private final JdbcClient db;
    private final Outbox outbox;
    private final RateLimiter limits;
    private final ApplicationEventPublisher events;

    public SupportService(JdbcClient db, Outbox outbox, RateLimiter limits, ApplicationEventPublisher events) {
        this.db = db;
        this.outbox = outbox;
        this.limits = limits;
        this.events = events;
    }

    /** The last 100 messages of one conversation, oldest first. */
    public List<Message> messages(long userId) {
        return db.sql("""
                        select id, from_admin, body, created_at from (
                            select * from support_message where user_id = ? order by id desc limit 100) m
                        order by id""")
                .param(userId).query(Message.class).list();
    }

    /** The latest conversations, for the admin only. */
    public List<Thread> threads() {
        return db.sql("""
                        select m.user_id, m.member_name as name, m.member_email as email,
                               m.body as last_message, not m.from_admin as waiting
                        from (select distinct on (user_id) * from support_message order by user_id, id desc) m
                        order by m.id desc limit 50""")
                .query(Thread.class).list();
    }

    /**
     * Stores a message from a member. The limit is here, so every way of writing to the desk shares it.
     *
     * @throws ApiException if the member has sent too many messages this minute
     */
    public void fromMember(CurrentUser member, String body) {
        limits.check("support:" + member.id(), MESSAGES_PER_MINUTE);
        insert(member.id(), member.name(), member.email(), false, body);
        events.publishEvent(new InboxChanged(member.email()));
    }

    /**
     * Stores the admin's answer and notifies the member.
     *
     * @throws ApiException if this member never wrote to the desk
     */
    @Transactional
    public void fromAdmin(long userId, String body) {
        Member member = db.sql("""
                        select member_name as name, member_email as email from support_message
                        where user_id = ? order by id desc limit 1""")
                .param(userId).query(Member.class).optional()
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Member not found"));
        insert(userId, member.name(), member.email(), true, body);
        outbox.add("ADMIN_REPLIED", UUID.randomUUID(), member.email(), "The gym admin replied to your message");
    }

    private void insert(long userId, String name, String email, boolean fromAdmin, String body) {
        db.sql("""
                        insert into support_message (user_id, member_name, member_email, from_admin, body)
                        values (?, ?, ?, ?, ?)""")
                .params(userId, name, email, fromAdmin, body.trim()).update();
    }
}
