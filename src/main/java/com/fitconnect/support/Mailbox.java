package com.fitconnect.support;

import com.fitconnect.common.ApiException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Holds chat messages until the other side's device has them, and then forgets them. Nothing is written to
 * disk, so messages not yet received are lost when the app restarts. It serves one copy of the app only.
 */
@Component
public class Mailbox {

    /** The front desk's box. Every admin reads the same one. */
    static final String DESK = "desk";
    static final int MAX_WAITING = 100;

    private final Map<String, List<Message>> boxes = new ConcurrentHashMap<>();

    /** The box of one member. */
    static String member(long userId) {
        return "member:" + userId;
    }

    /**
     * Leaves a message. The desk's box takes this many from each member, so one member cannot fill it for all.
     *
     * @throws ApiException if too many messages of this conversation are still waiting
     */
    void put(String box, Message message) {
        boxes.compute(box, (key, waiting) -> {
            List<Message> all = waiting == null ? new ArrayList<>() : new ArrayList<>(waiting);
            if (all.stream().filter(m -> m.userId() == message.userId()).count() >= MAX_WAITING) {
                throw new ApiException(HttpStatus.TOO_MANY_REQUESTS,
                        "Too many messages are waiting to be received. Try again later.");
            }
            all.add(message);
            return List.copyOf(all);
        });
    }

    /** What is waiting in a box, oldest first. It stays there until the reader says it arrived. */
    List<Message> waiting(String box) {
        return boxes.getOrDefault(box, List.of());
    }

    /** Forgets messages the reader's device has saved. Ids that are not there are ignored. */
    void received(String box, Collection<String> ids) {
        boxes.computeIfPresent(box, (key, waiting) -> {
            List<Message> left = waiting.stream().filter(m -> !ids.contains(m.id())).toList();
            return left.isEmpty() ? null : left;
        });
    }
}
