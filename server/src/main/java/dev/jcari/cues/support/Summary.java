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

    /** With journey attempts, the verdict speaks about the latest one instead of the last click. */
    static Summary of(String account, List<Step> steps, List<Gap> gaps, ChainCheck chain, ZoneId zone,
            List<JourneyAttempt> attempts) {
        List<Step> clicks = steps.stream().filter(step -> step.kind() == Kind.CLICK).toList();
        long errors = steps.stream().filter(Summary::isFailure).count();
        int missing = Gap.totalMissing(gaps);

        Verdict verdict = attempts.isEmpty() ? verdict(steps, clicks, zone) : journeyVerdict(attempts, zone);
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

    private static Verdict verdict(List<Step> steps, List<Step> clicks, ZoneId zone) {
        if (clicks.isEmpty()) {
            return steps.isEmpty()
                    ? new Verdict("unclear", "No steps were recorded in this period.",
                            "Try a wider date range, or check that the page loads the Cues script.")
                    : new Verdict("unclear", "No tagged actions in this period.",
                            "Only page views and field changes were recorded. Tag the buttons that matter with data-cues.");
        }
        Step click = clicks.getLast();
        String action = "“" + (click.label() != null ? click.label() : click.name()) + "”";
        Optional<Step> answer = responseTo(click, steps);
        if (answer.isEmpty()) {
            return new Verdict("unclear", "Clicked " + action + ", but no server answer was recorded.",
                    "The click was recorded " + when(click.occurredAt(), zone)
                            + ". The page may have closed first, or the request was a plain form post.");
        }
        Step response = answer.get();
        int status = response.status();
        String at = when(response.occurredAt(), zone);
        String request = response.requestId() != null ? " (request " + response.requestId() + ")" : "";
        if (status == 0) {
            return new Verdict("fail", "Clicked " + action + ". The request never reached the server.",
                    "The browser reported a network error " + at + ".");
        }
        if (status >= 500) {
            return new Verdict("fail", "Clicked " + action + ". The server failed.",
                    "The server answered with error " + status + " " + at + request + ".");
        }
        if (status >= 400) {
            return new Verdict("unclear", "Clicked " + action + ". The server turned it down.",
                    "The server answered " + status + " " + at + request + ".");
        }
        return new Verdict("ok", "Clicked " + action + ". The server accepted it.",
                "The server answered " + status + " " + at + request + ".");
    }

    private static Verdict journeyVerdict(List<JourneyAttempt> attempts, ZoneId zone) {
        JourneyAttempt latest = attempts.getLast();
        List<JourneyAttempt> same = attempts.stream().filter(a -> a.journey().equals(latest.journey())).toList();
        String name = latest.name();
        String of = " " + latest.reached() + " of " + latest.beats().size();
        JourneyAttempt.Beat lastBeat = latest.beats().get(Math.max(0, latest.reached() - 1));
        String when = when(lastBeat.at() != null ? lastBeat.at() : latest.endedAt(), zone);
        String request = latest.requestId() != null ? " (request " + latest.requestId() + ")" : "";

        return switch (latest.outcome()) {
            case "completed" -> new Verdict("ok",
                    name + ": completed" + (same.size() > 1 ? " on attempt " + same.size() : "") + ".",
                    lastBeat.says() + " " + when + (lastBeat.server() ? ", recorded by the server" : "") + request + "."
                            + (latest.failure() != null ? latest.failure().alsoReported() : ""));
            case "failed" -> {
                JourneyAttempt.Failure failure = latest.failure();
                String failedRequest = failure.requestId() != null ? " (request " + failure.requestId() + ")" : "";
                // A refusal (4xx) can be the customer's input as easily as a fault, so it is not painted as one.
                boolean refused = failure.status() >= 400 && failure.status() < 500;
                yield new Verdict(refused ? "unclear" : "fail", name + ": failed at step" + of + ".",
                        "The customer did try" + (latest.tries() > 1 ? " " + latest.tries() + " times" : "")
                                + ", but " + failure.reason() + failedRequest + " " + when + ".");
            }
            case "not-saved" -> new Verdict("unclear", name + ": accepted, but never saved.",
                    lastBeat.says() + " " + when + " and the server accepted it" + request + ", but “"
                            + latest.beats().get(latest.reached()).says() + "” was never recorded. Check the server side before deciding.");
            case "in-progress" -> new Verdict("unclear", name + ": in progress, step" + of + ".",
                    lastBeat.says() + " " + when + ". The customer may still be on it.");
            default -> new Verdict("unclear", name + ": stopped after step" + of + ".",
                    lastBeat.says() + " " + when + ", then nothing more."
                            + (latest.reached() < latest.beats().size()
                                    ? " “" + latest.beats().get(latest.reached()).says() + "” never happened." : "")
                            + (latest.missing() > 0 ? " Steps are missing right after it, often an ad blocker or a dropped connection." : ""));
        };
    }

    /** The first response after {@code click} in the same visit with the same tag. */
    private static Optional<Step> responseTo(Step click, List<Step> steps) {
        return steps.stream()
                .filter(step -> step.kind() == Kind.RESPONSE
                        && step.name().equals(click.name())
                        && step.visit() != null && step.visit().equals(click.visit())
                        && step.visitN() != null && click.visitN() != null && step.visitN() > click.visitN())
                .findFirst();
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
