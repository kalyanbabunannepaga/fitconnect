package com.fitconnect.common;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** A small per-minute limit kept in memory. Enough for a single instance. */
@Component
public class RateLimiter {

    private record Window(long minute, int count) {
    }

    private final Map<String, Window> windows = new ConcurrentHashMap<>();

    /**
     * Counts one use of this key.
     *
     * @throws ApiException if the key was already used this often in the current minute
     */
    public void check(String key, int perMinute) {
        long minute = System.currentTimeMillis() / 60_000;
        if (windows.size() > 10_000) {
            windows.values().removeIf(w -> w.minute() != minute);
        }
        Window window = windows.merge(key, new Window(minute, 1),
                (old, fresh) -> old.minute() == minute ? new Window(minute, old.count() + 1) : fresh);
        if (window.count() > perMinute) {
            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "Too many attempts. Wait a minute and try again.");
        }
    }
}
