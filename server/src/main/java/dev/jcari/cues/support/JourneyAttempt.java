package dev.jcari.cues.support;

import java.time.Instant;
import java.util.List;

/**
 * One try at a journey, as the support view shows it.
 *
 * @param outcome {@code completed}, {@code failed}, {@code not-saved}, {@code abandoned} or {@code in-progress}
 * @param reached how many of the journey's steps happened, in order
 * @param tries how many times the customer clicked the step the attempt is on
 * @param requestId the last request id seen in the attempt, if any
 * @param missing steps lost in a recording gap while the attempt was open
 * @param seqs the timeline entries that belong to this attempt
 * @param beats every step of the journey, in order, with what happened to it
 */
public record JourneyAttempt(
        String journey,
        String name,
        String outcome,
        int reached,
        int tries,
        Instant startedAt,
        Instant endedAt,
        String requestId,
        Failure failure,
        int missing,
        List<Long> seqs,
        List<Beat> beats) {

    /**
     * Why an attempt failed, or what the browser reported before the server recorded the result after
     * all. {@code status} 0 means the request never reached the server.
     */
    public record Failure(int status, String requestId, String reason) {

        /** Said of a completed attempt, so an earlier failure is not hidden. */
        String earlier() {
            return " Before that, the browser reported that " + reason + ".";
        }
    }

    /**
     * One step of the journey within this attempt.
     *
     * @param state {@code done}, {@code failed} or {@code todo}
     * @param at when it last happened, or null if it never did
     * @param tries how many times it happened
     */
    public record Beat(String says, String state, boolean server, Instant at, int tries, String requestId) {
    }
}
