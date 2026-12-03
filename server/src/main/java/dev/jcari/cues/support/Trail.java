package dev.jcari.cues.support;

import dev.jcari.cues.ledger.ChainCheck;
import dev.jcari.cues.ledger.Hold;
import java.time.Instant;
import java.util.List;
import java.util.Map;

/**
 * Everything the support view shows for one account and date range.
 *
 * @param hold who keeps this trail from being deleted by retention, or null
 */
public record Trail(
        String account,
        Instant from,
        Instant to,
        Summary summary,
        ChainCheck chain,
        Hold hold,
        List<JourneyAttempt> journeys,
        List<Entry> entries) {

    /**
     * One row of the timeline: a stored step, or a gap where steps are missing.
     *
     * @param type {@code step} or {@code gap}
     * @param kind {@code view}, {@code click}, {@code response}, {@code event}, {@code access} or {@code gap}
     * @param problem whether the row shows a failure or missing steps
     */
    public record Entry(
            String type,
            Long seq,
            String kind,
            String source,
            String name,
            String label,
            Integer status,
            String requestId,
            Map<String, String> detail,
            Instant at,
            Integer missing,
            boolean problem) {
    }
}
