package com.fitconnect.live;

import com.fitconnect.auth.CurrentUser;
import com.fitconnect.common.ApiException;
import org.springframework.context.event.ContextClosedEvent;
import org.springframework.context.event.EventListener;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter.SseEventBuilder;

import java.io.IOException;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;
import java.util.stream.Stream;

/**
 * Tells open pages that something changed (Server-Sent Events). It only ever says "changed", never what, so a
 * mistake here cannot show one member's data to another.
 *
 * <p>Connections are kept in memory. With several copies of the app, a page hears only about changes handled by
 * the copy it is connected to; the page's own slow poll covers the rest.
 */
@Service
public class LiveUpdates {

    static final int MAX_PER_PERSON = 5;

    private record Connection(CurrentUser user, SseEmitter emitter) {
    }

    private final Map<String, List<Connection>> connections = new ConcurrentHashMap<>();
    private final Presence presence;

    LiveUpdates(Presence presence) {
        this.presence = presence;
    }

    /**
     * Opens a stream that ends when the login does.
     *
     * @param loginEnds when the token that opened the stream expires
     * @throws ApiException if the login has ended or this person has too many streams open
     */
    public SseEmitter open(CurrentUser user, Instant loginEnds) {
        Duration life = Duration.between(Instant.now(), loginEnds);
        if (!life.isPositive()) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "Please log in again");
        }
        SseEmitter emitter = new SseEmitter(life.toMillis());
        Connection connection = new Connection(user, emitter);
        emitter.onTimeout(emitter::complete);
        emitter.onError(e -> remove(connection));
        emitter.onCompletion(() -> remove(connection));
        add(connection);
        // Sends the headers now, so the page knows that from here on it misses nothing.
        send(connection, SseEmitter.event().comment("connected"));
        return emitter;
    }

    /** Tells the member and every admin, once the change is saved. Events outside a transaction are saved already. */
    @TransactionalEventListener(fallbackExecution = true)
    public void onChange(InboxChanged change) {
        sendTo(all().filter(c -> c.user().admin() || c.user().email().equals(change.email())),
                () -> SseEmitter.event().data("changed"));
    }

    /** Writes to every stream, because only writing shows that the other side has gone. */
    @Scheduled(fixedDelay = 20_000)
    public void heartbeat() {
        sendTo(all(), () -> SseEmitter.event().comment("still here"));
    }

    /** Ends every stream, which would otherwise hold up a shutdown until the last login ends. */
    @EventListener(ContextClosedEvent.class)
    public void closeAll() {
        all().toList().forEach(connection -> connection.emitter().complete());
    }

    private Stream<Connection> all() {
        return connections.values().stream().flatMap(List::stream);
    }

    /** Uses a thread for each stream, so one slow reader cannot delay the others or the caller. */
    private void sendTo(Stream<Connection> receivers, Supplier<SseEventBuilder> event) {
        receivers.forEach(connection -> Thread.startVirtualThread(() -> send(connection, event.get())));
    }

    private void send(Connection connection, SseEventBuilder event) {
        try {
            connection.emitter().send(event);
        } catch (IOException | IllegalStateException e) {
            remove(connection); // the page was closed; the server cleans up the request itself
        }
    }

    private void add(Connection connection) {
        // compute() handles one person at a time, so parallel requests cannot pass the limit together.
        connections.compute(connection.user().email(), (email, open) -> {
            if (open == null) {
                presence.arrived(connection.user());
                return List.of(connection);
            }
            if (open.size() >= MAX_PER_PERSON) {
                throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "Too many open pages");
            }
            return Stream.concat(open.stream(), Stream.of(connection)).toList();
        });
    }

    private void remove(Connection connection) {
        connections.computeIfPresent(connection.user().email(), (email, open) -> {
            List<Connection> left = open.stream().filter(c -> c != connection).toList();
            if (left.isEmpty()) {
                presence.left(connection.user());
                return null;
            }
            return left;
        });
    }
}
