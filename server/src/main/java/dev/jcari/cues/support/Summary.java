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

    static Summary of(String account, List<Step> steps, List<Gap> gaps, ChainCheck chain, ZoneId zone) {
        List<Step> clicks = steps.stream().filter(step -> step.kind() == Kind.CLICK).toList();
        long errors = steps.stream().filter(Summary::isFailure).count();
        int missing = Gap.totalMissing(gaps);

        Verdict verdict = verdict(steps, clicks, zone);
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
                            "Only page views were recorded. Tag the buttons that matter with data-cues.");
        }
        Step click = clicks.getLast();
        String action = "“" + (click.label() != null ? click.label() : click.name()) + "”";
        Optional<Step> answer = responseTo(click, steps);
        if (answer.isEmpty()) {
            return new Verdict("unclear", "Clicked " + action + ", but no server answer was recorded.",
                    "The click was recorded " + when(click.occurredAt(), zone)
                            + ". The page may have closed first, or the request did not use fetch.");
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
