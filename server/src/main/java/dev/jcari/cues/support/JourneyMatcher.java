package dev.jcari.cues.support;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Groups one account's timeline into attempts and says what was recorded in each. It reports and never
 * guesses:
 * <ul>
 *   <li>everything under one {@code data-cues} name is one attempt until 30 quiet minutes pass;</li>
 *   <li>an answer belongs to the latest click with the same label that has none, or to no click;</li>
 *   <li>a save completes an attempt only when it carries the id of a request the browser saw answered;</li>
 *   <li>a failure is always named in the title, even when the attempt was saved.</li>
 * </ul>
 */
final class JourneyMatcher {

    static final Duration QUIET = Duration.ofMinutes(30);

    private JourneyMatcher() {
    }

    static List<JourneyAttempt> match(List<Trail.Entry> entries, Instant now) {
        Set<String> tags = entries.stream().filter(entry -> !"event".equals(entry.kind()) && isPart(entry))
                .map(Trail.Entry::name).collect(Collectors.toSet());
        Map<String, Attempt> open = new HashMap<>();
        List<Attempt> attempts = new ArrayList<>();
        entries.stream().filter(entry -> isPart(entry) && tags.contains(entry.name()))
                .sorted(Comparator.comparing(Trail.Entry::at)).forEach(entry -> {
                    Attempt attempt = open.get(entry.name());
                    if (attempt == null || Duration.between(attempt.lastAt(), entry.at()).compareTo(QUIET) > 0) {
                        attempt = new Attempt(entry.name());
                        open.put(entry.name(), attempt);
                        attempts.add(attempt);
                    }
                    attempt.add(entry);
                });
        List<Trail.Entry> gaps = entries.stream().filter(entry -> "gap".equals(entry.kind())).toList();
        return attempts.stream().map(attempt -> attempt.toResult(gaps, now))
                .sorted(Comparator.comparing(JourneyAttempt::endedAt)).toList();
    }

    private static boolean isPart(Trail.Entry entry) {
        return switch (entry.kind()) {
            case "click", "change", "response", "event" -> true;
            default -> false;
        };
    }

    /** One click, change or save, with the answer a click got. */
    private static final class Row {

        final Trail.Entry step;
        Trail.Entry answer;

        Row(Trail.Entry step) {
            this.step = step;
        }

        boolean is(String kind) {
            return kind.equals(step.kind());
        }

        boolean failed() {
            return answer != null && (answer.status() == 0 || answer.status() >= 400);
        }

        boolean accepted() {
            return answer != null && !failed();
        }

        /** A server fault says more than a lost answer, and that more than a refusal, which can be the customer's input. */
        int severity() {
            return answer.status() >= 500 ? 2 : answer.status() == 0 ? 1 : 0;
        }

        String quoted() {
            return step.label() == null ? is("change") ? "a field" : "a button" : "“" + step.label() + "”";
        }

        String says() {
            return is("click") ? "Clicked " + quoted()
                    : is("change") ? "Changed " + quoted()
                    : is("event") ? "Saved by the server"
                    : "An answer to " + quoted() + ", whose click was not recorded";
        }

        String note() {
            return answer == null ? null
                    : answer.status() == 0 ? "no answer reached the browser"
                    : answer.status() >= 500 ? "the server failed with error " + answer.status()
                    : answer.status() >= 400 ? "the server refused it with error " + answer.status()
                    : "the server accepted it";
        }

        JourneyAttempt.Beat toBeat(boolean tied) {
            return new JourneyAttempt.Beat(says() + (is("event") && !tied ? ", not tied to a click" : ""),
                    failed() ? "failed" : "done", is("event"), step.at(),
                    answer == null ? step.requestId() : answer.requestId(), note());
        }
    }

    private static final class Attempt {

        private final String tag;
        private final List<Trail.Entry> entries = new ArrayList<>();
        private final List<Row> rows = new ArrayList<>();

        Attempt(String tag) {
            this.tag = tag;
        }

        Instant lastAt() {
            return entries.getLast().at();
        }

        void add(Trail.Entry entry) {
            entries.add(entry);
            if (!"response".equals(entry.kind())) {
                rows.add(new Row(entry));
                return;
            }
            rows.reversed().stream()
                    .filter(row -> row.is("click") && row.answer == null && Objects.equals(row.step.label(), entry.label()))
                    .findFirst().orElseGet(() -> {
                        rows.add(new Row(entry));
                        return rows.getLast();
                    }).answer = entry;
        }

        JourneyAttempt toResult(List<Trail.Entry> gaps, Instant now) {
            List<Row> saves = rows.stream().filter(row -> row.is("event")).toList();
            List<Row> saved = rows.stream().filter(row -> row.answer != null && row.answer.requestId() != null
                    && saves.stream().anyMatch(save -> row.answer.requestId().equals(save.step.requestId()))).toList();
            List<Row> failures = rows.stream().filter(Row::failed).toList();
            List<Row> accepted = rows.stream().filter(Row::accepted).toList();
            List<Row> after = saved.isEmpty() ? rows : rows.subList(rows.indexOf(saved.getLast()) + 1, rows.size());
            // A failure is open until the same step is accepted later. The save settles what came before it.
            List<Row> open = failures.stream().filter(row -> after.contains(row) && accepted.stream()
                    .noneMatch(later -> rows.indexOf(later) > rows.indexOf(row) && later.says().equals(row.says()))).toList();
            boolean again = after.stream().anyMatch(row -> row.accepted() && saved.stream().anyMatch(save -> save.says().equals(row.says())));

            String says;
            String outcome;
            if (!open.isEmpty()) {
                outcome = "failed";
                says = (saved.isEmpty() ? "" : "saved, then ") + "failed at " + worst(open).quoted();
            } else if (!saved.isEmpty()) {
                outcome = again ? "not-saved" : "completed";
                says = (again ? "saved, then accepted again with no save of that" : "completed")
                        + (failures.isEmpty() ? "" : ", with a failure at " + worst(failures).quoted());
            } else if (!saves.isEmpty() || !accepted.isEmpty()) {
                outcome = "not-saved";
                says = (failures.isEmpty() ? "" : "failed at " + worst(failures).quoted() + ", then ")
                        + (saves.isEmpty() ? "accepted, but no save was recorded" : "saved by the server, but not tied to a click");
            } else if (Duration.between(lastAt(), now).compareTo(QUIET) <= 0) {
                outcome = "in-progress";
                says = "in progress";
            } else {
                outcome = "abandoned";
                says = "stopped after " + rows.getLast().quoted();
            }
            String tone = "completed".equals(outcome) ? "ok" : !open.isEmpty() && worst(open).severity() > 0 ? "fail" : "unclear";
            List<JourneyAttempt.Beat> beats = new ArrayList<>(rows.stream().map(row -> row.toBeat(saved.stream()
                    .anyMatch(tied -> tied.answer.requestId().equals(row.step.requestId())))).toList());
            if (saves.isEmpty()) {
                beats.add(new JourneyAttempt.Beat("Saved by the server", "todo", true, null, null, null));
            }
            int missing = gaps.stream().filter(gap -> !gap.at().isBefore(entries.getFirst().at()) && !gap.at().isAfter(lastAt()))
                    .mapToInt(Trail.Entry::missing).sum();
            return new JourneyAttempt(tag, Names.title(tag), outcome, Names.title(tag) + ": " + says + ".", tone,
                    entries.getFirst().at(), lastAt(), missing, entries.stream().map(Trail.Entry::seq).toList(), beats);
        }

        /** The worst failure, the latest of equals. */
        private static Row worst(List<Row> failures) {
            return failures.stream().max(Comparator.comparingInt(Row::severity)
                    .thenComparing(failures::indexOf)).orElseThrow();
        }
    }
}
