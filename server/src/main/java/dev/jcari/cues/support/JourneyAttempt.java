package dev.jcari.cues.support;

import java.time.Instant;
import java.util.List;

/**
 * One try at a journey, as the support view shows it. A journey is everything under one
 * {@code data-cues} name, plus the server events with the same name that say it was saved.
 *
 * @param journey the {@code data-cues} name
 * @param outcome {@code completed}, {@code failed}, {@code not-saved}, {@code abandoned} or {@code in-progress}
 * @param title the outcome as a sentence
 * @param tone {@code ok}, {@code fail} or {@code unclear}
 * @param missing steps lost in a recording gap during the attempt
 * @param seqs the timeline entries that belong to this attempt
 * @param beats what was recorded, in order
 */
public record JourneyAttempt(
        String journey,
        String name,
        String outcome,
        String title,
        String tone,
        Instant startedAt,
        Instant endedAt,
        int missing,
        List<Long> seqs,
        List<Beat> beats) {

    /**
     * One thing that was recorded, or the save that was not.
     *
     * @param state {@code done}, {@code failed} or {@code todo}
     * @param server whether this is the server's save
     * @param at when it happened, or null if it was not recorded
     * @param note how the server answered, or null
     */
    public record Beat(String says, String state, boolean server, Instant at, String requestId, String note) {
    }
}
