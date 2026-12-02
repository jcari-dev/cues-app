package dev.jcari.cues.support;

import java.time.Instant;
import java.util.List;

/**
 * One try at a journey, as the support view shows it. A journey is everything under one
 * {@code data-cues} name, plus the server event with the same name that says it was saved.
 *
 * @param journey the {@code data-cues} name
 * @param outcome {@code completed}, {@code failed}, {@code not-saved}, {@code abandoned} or {@code in-progress}
 * @param last the step the outcome is about, such as {@code “Continue”}
 * @param lastSays the same step as a sentence, such as {@code Clicked “Continue”}
 * @param lastAt when that step happened
 * @param tries how many times the customer clicked the step that failed
 * @param requestId the request id of that step, if any
 * @param accepted the latest step the server accepted, or null
 * @param laterSave when the server recorded a save that could not be tied to this attempt, or null
 * @param missing steps lost in a recording gap while the attempt was open
 * @param seqs the timeline entries that belong to this attempt
 * @param beats what the customer did, in order, and whether the server saved it
 */
public record JourneyAttempt(
        String journey,
        String name,
        String outcome,
        String last,
        String lastSays,
        Instant lastAt,
        int tries,
        Instant startedAt,
        Instant endedAt,
        String requestId,
        Failure failure,
        String accepted,
        Instant laterSave,
        int missing,
        List<Long> seqs,
        List<Beat> beats) {

    /** The beat that says whether the server saved it. */
    Beat save() {
        return beats.stream().filter(Beat::server).findFirst().orElseThrow();
    }

    /** What happened around the save, for a completed attempt. */
    String besidesTheSave() {
        return (failure != null ? failure.alsoReported() : "")
                + (beats.getLast().server() ? "" : " After that: " + beats.getLast().says() + ".");
    }

    /** What the server accepted before the last step, so an accepted request is not hidden by a later click. */
    String acceptedBefore() {
        return accepted == null || accepted.equals(last) ? "" : " Before that, the server accepted " + accepted + ".";
    }

    /**
     * Why an attempt failed, or what the browser reported although the server recorded the save.
     * {@code status} 0 means the request never reached the server.
     */
    public record Failure(int status, String requestId, String reason) {

        /** Said of a completed attempt, so what the customer saw is not hidden. */
        String alsoReported() {
            return " The browser also reported that " + reason + ".";
        }
    }

    /**
     * One thing that happened in this attempt. One beat is always the save.
     *
     * @param state {@code done}, {@code failed} or {@code todo}
     * @param at when it last happened, or null if it was not recorded
     * @param tries how many times in a row it happened
     * @param error why it failed, or null
     */
    public record Beat(String says, String state, boolean server, Instant at, int tries, String requestId, String error) {
    }
}
