package dev.jcari.cues.ingest;

import java.time.Clock;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import org.springframework.stereotype.Component;

/** Allows a fixed number of batches per account per minute. Counts live in memory only. */
@Component
class RateLimiter {

    static final int BATCHES_PER_MINUTE = 120;

    private final Clock clock;
    private final Map<String, AtomicInteger> counts = new ConcurrentHashMap<>();
    private long minute;

    RateLimiter(Clock clock) {
        this.clock = clock;
    }

    boolean tryAcquire(String key) {
        long now = clock.millis() / 60_000;
        synchronized (this) {
            if (now != minute) {
                counts.clear();
                minute = now;
            }
        }
        return counts.computeIfAbsent(key, k -> new AtomicInteger()).incrementAndGet() <= BATCHES_PER_MINUTE;
    }
}
