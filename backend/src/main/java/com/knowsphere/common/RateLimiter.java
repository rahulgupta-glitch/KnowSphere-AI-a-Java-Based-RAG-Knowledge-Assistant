package com.knowsphere.common;

import java.time.Duration;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.LongSupplier;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Small in-memory fixed-window limiter. Sufficient for a single instance; swap for Redis when scaling out. */
@Component
public class RateLimiter {
    private static final int MAX_KEYS = 100_000;

    private static final class Window {
        final long start; final long lengthMs; int count;
        Window(long start, long lengthMs) { this.start = start; this.lengthMs = lengthMs; this.count = 1; }
    }

    private final ConcurrentHashMap<String, Window> windows = new ConcurrentHashMap<>();
    private final LongSupplier clock;

    public RateLimiter() { this(System::currentTimeMillis); }
    public RateLimiter(LongSupplier clock) { this.clock = clock; }

    /** Counts one hit for the key; throws 429 when the limit within the window is exceeded. */
    public void check(String key, int limit, Duration window) {
        long now = clock.getAsLong();
        long ms = window.toMillis();
        if (windows.size() > MAX_KEYS) windows.clear();
        Window w = windows.compute(key, (k, old) -> {
            if (old == null || now - old.start >= old.lengthMs) return new Window(now, ms);
            old.count++;
            return old;
        });
        if (w.count > limit) throw ApiException.tooManyRequests();
    }

    @Scheduled(fixedDelay = 60_000)
    void cleanup() {
        long now = clock.getAsLong();
        windows.entrySet().removeIf(e -> now - e.getValue().start >= e.getValue().lengthMs);
    }
}
