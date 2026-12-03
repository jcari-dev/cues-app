package dev.jcari.cues.ingest;

import java.time.Clock;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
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
        private final Map<String, Integer> counts = new ConcurrentHashMap<>();
        private long current;

        Window(long millis, int limit) {
            this.millis = millis;
            this.limit = limit;
        }

        boolean tryAcquire(String key, int count, long now) {
            synchronized (this) {
                if (now / millis != current) {
                    counts.clear();
                    current = now / millis;
                }
            }
            // Only what is let through counts, so refused retries never use up the limit.
            boolean[] allowed = new boolean[1];
            counts.compute(key, (k, used) -> {
                allowed[0] = (used == null ? 0 : used) + count <= limit;
                return allowed[0] ? (used == null ? 0 : used) + count : used;
            });
            return allowed[0];
        }
    }
}
