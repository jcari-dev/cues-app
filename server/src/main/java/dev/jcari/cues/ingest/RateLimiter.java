package dev.jcari.cues.ingest;

import java.time.Clock;
import java.util.HashMap;
import java.util.Map;
import org.springframework.stereotype.Component;

/** Limits batches per account per minute and steps per account per day. Counts live in memory only. */
@Component
class RateLimiter {

    static final int BATCHES_PER_MINUTE = 120;
    static final int STEPS_PER_DAY = 10_000;

    private final Window batches = new Window(60_000, BATCHES_PER_MINUTE);
    private final Window steps = new Window(86_400_000, STEPS_PER_DAY);
    private final Clock clock;

    RateLimiter(Clock clock) {
        this.clock = clock;
    }

    boolean tryAcquire(String account) {
        return batches.tryAcquire(account, 1, clock.millis());
    }

    boolean tryAcquireSteps(String account, int count) {
        return steps.tryAcquire(account, count, clock.millis());
    }

    private static final class Window {

        private final long millis;
        private final int limit;
        private final Map<String, Integer> counts = new HashMap<>();
        private long current;

        Window(long millis, int limit) {
            this.millis = millis;
            this.limit = limit;
        }

        /** Only what is let through counts, so refused retries never use up the limit. */
        synchronized boolean tryAcquire(String key, int count, long now) {
            if (now / millis != current) {
                counts.clear();
                current = now / millis;
            }
            int used = counts.getOrDefault(key, 0) + count;
            if (used > limit) {
                return false;
            }
            counts.put(key, used);
            return true;
        }
    }
}
