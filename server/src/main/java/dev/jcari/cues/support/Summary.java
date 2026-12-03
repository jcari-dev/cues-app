package dev.jcari.cues.support;

import dev.jcari.cues.ledger.ChainCheck;
import dev.jcari.cues.ledger.Kind;
import dev.jcari.cues.ledger.Step;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * The plain-language verdict at the top of the support view. It comes from fixed rules over the
 * steps, never a guess, and each sentence points at steps in the timeline.
 *
 * @param tone {@code ok}, {@code fail} or {@code unclear}
 * @param ticket a paragraph a rep can paste into a support ticket
 */
public record Summary(String tone, String title, String detail, List<Fact> facts, String ticket) {

    private static final int MAX_FACTS = 5;
    private static final DateTimeFormatter WHEN = DateTimeFormatter.ofPattern("MMM d 'at' h:mm:ss a", Locale.US);

    /** One yes/no line under the verdict. {@code state} is {@code yes}, {@code no} or {@code partly}. */
    public record Fact(String label, String value, String state) {
    }

    /** The verdict speaks about the latest journey attempt. */
    static Summary of(String account, List<Step> steps, List<Trail.Entry> events, List<Gap> gaps, ChainCheck chain,
            ZoneId zone, List<JourneyAttempt> attempts) {
        List<Step> clicks = steps.stream().filter(step -> step.kind() == Kind.CLICK).toList();
        long errors = steps.stream().filter(Summary::isFailure).count();
        int missing = Gap.totalMissing(gaps);

        Verdict verdict = attempts.isEmpty() ? verdict(steps, events, zone) : journeyVerdict(attempts, zone);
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
        return step.kind() == Kind.RESPONSE && step.status() != null && step.status() >= 500;
    }

    private static Verdict verdict(List<Step> steps, List<Trail.Entry> events, ZoneId zone) {
        if (!events.isEmpty()) {
            Trail.Entry latest = events.getLast();
            return new Verdict("unclear", "No clicks were recorded in this period, only server records.",
                    "Latest: " + title(latest.name()) + " " + when(latest.at(), zone) + ".");
        }
        return steps.isEmpty()
                ? new Verdict("unclear", "No steps were recorded in this period.",
                        "Try a wider date range, or check that the page loads the Cues script.")
                : new Verdict("unclear", "No tagged actions in this period.",
                        "Nothing the customer did was inside an element with data-cues.");
    }

    private static Verdict journeyVerdict(List<JourneyAttempt> attempts, ZoneId zone) {
        JourneyAttempt latest = attempts.getLast();
        List<String> facts = new ArrayList<>();
        List<JourneyAttempt.Beat> told = latest.beats().stream().filter(beat -> beat.note() != null || (beat.server() && beat.at() != null)).toList();
        told.stream().skip(Math.max(0, told.size() - MAX_FACTS)).forEach(beat -> facts.add(
                beat.says() + " " + when(beat.at(), zone) + (beat.note() == null ? "" : ": " + beat.note())
                        + (beat.requestId() == null ? "" : " (request " + beat.requestId() + ")") + "."));
        if (told.size() > MAX_FACTS) {
            facts.addFirst(told.size() - MAX_FACTS + " earlier answers are in the timeline.");
        }
        JourneyAttempt.Beat last = latest.beats().reversed().stream().filter(beat -> beat.at() != null).findFirst().orElseThrow();
        if (!told.contains(last)) {
            facts.add((told.isEmpty() ? "" : "Last: ") + last.says() + " " + when(last.at(), zone)
                    + ("abandoned".equals(latest.outcome()) ? ", then nothing more was recorded." : "."));
        }
        // Other attempts are named too.
        attempts.reversed().stream().skip(1).limit(MAX_FACTS)
                .forEach(other -> facts.add("Before that, " + when(other.endedAt(), zone) + ", " + other.title()));
        List<JourneyAttempt> unnamed = attempts.subList(0, Math.max(0, attempts.size() - 1 - MAX_FACTS));
        if (!unnamed.isEmpty()) {
            facts.add(plural(unnamed.size(), "earlier attempt is", "earlier attempts are") + " in the timeline; "
                    + unnamed.stream().filter(attempt -> "failed".equals(attempt.outcome())).count() + " failed.");
        }
        return new Verdict(latest.tone(), latest.title(), String.join(" ", facts));
    }

    /** {@code cancel-subscription} as a title: "Cancel subscription". */
    static String title(String tag) {
        String words = tag.replaceAll("[-_.]+", " ").strip();
        return words.substring(0, 1).toUpperCase(Locale.ROOT) + words.substring(1);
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
