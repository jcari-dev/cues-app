package dev.jcari.cues.support;

import dev.jcari.cues.ledger.ChainCheck;
import dev.jcari.cues.ledger.Kind;
import dev.jcari.cues.ledger.Step;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * The plain-language verdict at the top of the support view. It comes from fixed rules over the
 * steps, never a guess, and each sentence points at steps in the timeline.
 *
 * @param tone {@code ok}, {@code fail} or {@code unclear}
 * @param ticket a paragraph a rep can paste into a support ticket
 */
public record Summary(String tone, String title, String detail, List<Fact> facts, String ticket) {

    private static final DateTimeFormatter WHEN = DateTimeFormatter.ofPattern("MMM d 'at' h:mm:ss a", Locale.US);

    /** One yes/no line under the verdict. {@code state} is {@code yes}, {@code no} or {@code partly}. */
    public record Fact(String label, String value, String state) {
    }

    /** The verdict speaks about the latest journey attempt. */
    static Summary of(String account, List<Step> steps, List<Gap> gaps, ChainCheck chain, ZoneId zone,
            List<JourneyAttempt> attempts) {
        List<Step> clicks = steps.stream().filter(step -> step.kind() == Kind.CLICK).toList();
        long errors = steps.stream().filter(Summary::isFailure).count();
        int missing = Gap.totalMissing(gaps);

        Verdict verdict = attempts.isEmpty() ? verdict(steps) : journeyVerdict(attempts, zone);
        String detail = verdict.detail;
        if (missing > 0) {
            detail += " " + plural(missing, "step is", "steps are") + " missing from this trail, so part of it is unknown.";
        }
        String tone = verdict.tone;
        String title = verdict.title;
        if (!chain.intact()) {
            tone = "fail";
            title = "This trail failed its integrity check.";
            detail = chain.problem() + " Do not rely on this trail until it is investigated.";
        }

        List<Fact> facts = List.of(
                new Fact("Tagged actions", clicks.isEmpty() ? "None" : Integer.toString(clicks.size()),
                        clicks.isEmpty() ? "partly" : "yes"),
                new Fact("Server errors", errors == 0 ? "None" : Long.toString(errors), errors == 0 ? "yes" : "no"),
                new Fact("Missing steps", missing == 0 ? "None" : Integer.toString(missing), missing == 0 ? "yes" : "partly"));

        String ticket = "Account " + account + ": " + title + " " + detail
                + (chain.intact() ? " Evidence chain intact." : " Evidence chain BROKEN.");
        return new Summary(tone, title, detail, facts, ticket);
    }

    static boolean isFailure(Step step) {
        return step.kind() == Kind.RESPONSE && step.status() != null && (step.status() == 0 || step.status() >= 500);
    }

    private static Verdict verdict(List<Step> steps) {
        return steps.isEmpty()
                ? new Verdict("unclear", "No steps were recorded in this period.",
                        "Try a wider date range, or check that the page loads the Cues script.")
                : steps.stream().anyMatch(Summary::isFailure)
                ? new Verdict("fail", "A failed request was recorded, but not the click before it.",
                        "The click was lost, or is outside the chosen dates.")
                : new Verdict("unclear", "No tagged actions in this period.",
                        "Nothing the customer did was inside an element with data-cues.");
    }

    private static Verdict journeyVerdict(List<JourneyAttempt> attempts, ZoneId zone) {
        JourneyAttempt latest = attempts.getLast();
        List<JourneyAttempt> same = attempts.stream().filter(a -> a.journey().equals(latest.journey())).toList();
        String name = latest.name();
        String did = latest.lastSays() + " " + when(latest.lastAt(), zone);
        String request = latest.requestId() != null ? " (request " + latest.requestId() + ")" : "";
        JourneyAttempt.Failure failure = latest.failure();

        if ("completed".equals(latest.outcome())) {
            return new Verdict("ok", name + ": completed" + (same.size() > 1 ? " on attempt " + same.size() : "") + ".",
                    "Saved by the server " + when(latest.save().at(), zone)
                            + (latest.save().requestId() != null ? " (request " + latest.save().requestId() + ")" : "") + "."
                            + latest.besidesTheSave());
        }
        Verdict verdict = switch (latest.outcome()) {
            case "failed" -> {
                String failedRequest = failure.requestId() != null ? " (request " + failure.requestId() + ")" : "";
                // A refusal (4xx) can be the customer's input as easily as a fault, so it is not painted as one.
                boolean refused = failure.status() >= 400 && failure.status() < 500;
                yield new Verdict(refused ? "unclear" : "fail", name + ": failed at " + latest.last() + ".",
                        "The customer did try" + (latest.tries() > 1 ? " " + latest.tries() + " times" : "")
                                + ", but " + failure.reason() + failedRequest + " " + when(latest.lastAt(), zone) + ".");
            }
            case "not-saved" -> new Verdict("unclear", name + ": accepted, but no save was recorded.",
                    did + " and the server accepted it" + request + ", but it did not record a save. Check the server side before deciding.");
            case "in-progress" -> new Verdict("unclear", name + ": in progress.", did + ". The customer may still be on it.");
            default -> new Verdict("unclear", name + ": stopped after " + latest.last() + ".",
                    did + ", then nothing more. No save was recorded." + latest.acceptedBefore()
                            + (latest.missing() > 0 ? " Steps are missing in it, often an ad blocker or a dropped connection." : ""));
        };
        String more = "";
        if (latest.laterSave() != null) {
            more += " The server recorded a save " + when(latest.laterSave(), zone) + " that could not be tied to this attempt.";
        }
        Optional<Instant> saved = same.stream().filter(a -> "completed".equals(a.outcome()))
                .map(a -> a.save().at()).reduce((first, second) -> second);
        if (saved.isPresent()) {
            more += " An earlier attempt was saved by the server " + when(saved.get(), zone) + ".";
        }
        return new Verdict(verdict.tone, verdict.title, verdict.detail + more);
    }

    private static String when(Instant instant, ZoneId zone) {
        return "on " + WHEN.withZone(zone).format(instant);
    }

    private static String plural(int count, String one, String many) {
        return count + " " + (count == 1 ? one : many);
    }

    private record Verdict(String tone, String title, String detail) {
    }
}
