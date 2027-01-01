package com.fitconnect.live;

import com.fitconnect.auth.CurrentUser;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Who has the app open, and who had it open lately. Kept in memory only: after a restart everyone reads as
 * offline until they come back.
 */
@Component
public class Presence {

    /** Online now, or how many minutes ago. The minutes are null if they have not been seen. */
    public record Status(boolean online, Long minutesAgo) {
    }

    private static final Status UNSEEN = new Status(false, null);

    private record Seen(boolean admin, boolean online, Instant at) {
    }

    private final Map<String, Seen> people = new ConcurrentHashMap<>();
    private final Clock clock;

    Presence() {
        this(Clock.systemUTC());
    }

    Presence(Clock clock) {
        this.clock = clock;
    }

    /** This person now has a page open. */
    void arrived(CurrentUser user) {
        people.put(user.email(), new Seen(user.admin(), true, clock.instant()));
    }

    /** This person's last open page has closed. */
    void left(CurrentUser user) {
        people.put(user.email(), new Seen(user.admin(), false, clock.instant()));
    }

    /** The front desk as a member sees it: online if any admin is, otherwise when the latest one left. */
    public Status desk() {
        return people.values().stream().filter(Seen::admin).map(this::status)
                .reduce(UNSEEN, Presence::closer);
    }

    /** Every member seen since the app started, by email address. For admins only. */
    public Map<String, Status> members() {
        Map<String, Status> members = new HashMap<>();
        people.forEach((email, seen) -> {
            if (!seen.admin()) {
                members.put(email, status(seen));
            }
        });
        return members;
    }

    private Status status(Seen seen) {
        return seen.online() ? new Status(true, 0L)
                : new Status(false, Duration.between(seen.at(), clock.instant()).toMinutes());
    }

    private static Status closer(Status first, Status second) {
        if (first.online() || second.minutesAgo() == null) {
            return first;
        }
        if (second.online() || first.minutesAgo() == null) {
            return second;
        }
        return first.minutesAgo() <= second.minutesAgo() ? first : second;
    }
}
