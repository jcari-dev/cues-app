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
 *   <li>a save completes an attempt only when it carries the id of a request the browser saw answered,
 *   however much later it comes;</li>
 *   <li>the title names the worst failure, even when the attempt was saved, and any save that fits no click.</li>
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
        Map<String, Attempt> answered = new HashMap<>();
        Set<String> requests = entries.stream().filter(entry -> "response".equals(entry.kind())).map(JourneyMatcher::request).collect(Collectors.toSet());
        entries.stream().filter(entry -> isPart(entry) && tags.contains(entry.name()) && !isTied(entry, requests))
                .sorted(Comparator.comparing(Trail.Entry::at)).forEach(entry -> {
                    Attempt attempt = open.get(entry.name());
                    if (attempt == null || Duration.between(attempt.lastAt, entry.at()).compareTo(QUIET) > 0) {
                        attempt = new Attempt(entry.name());
                        open.put(entry.name(), attempt);
                        attempts.add(attempt);
                    }
                    attempt.lastAt = entry.at();
                    attempt.add(entry);
                    if ("response".equals(entry.kind())) {
                        answered.putIfAbsent(request(entry), attempt);
                    }
                });
        entries.stream().filter(entry -> isTied(entry, requests)).sorted(Comparator.comparing(Trail.Entry::at))
                .forEach(entry -> answered.get(request(entry)).add(entry));
        List<Trail.Entry> gaps = entries.stream().filter(entry -> "gap".equals(entry.kind())).toList();
        return attempts.stream().map(attempt -> attempt.toResult(gaps, now))
                .sorted(Comparator.comparing(JourneyAttempt::endedAt)).toList();
    }

    private static String request(Trail.Entry entry) {
        return entry.name() + " " + entry.requestId();
    }

    /** Whether this is the save of a request the browser saw answered. */
    private static boolean isTied(Trail.Entry entry, Set<String> requests) {
        return "event".equals(entry.kind()) && entry.requestId() != null && requests.contains(request(entry));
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
        /** The request was sent again after its session expired, so its 401 is not the outcome. */
        boolean renewed;

        Row(Trail.Entry step) {
            this.step = step;
        }

        boolean is(String kind) {
            return kind.equals(step.kind());
        }

        boolean failed() {
            return answer != null && !renewed && (answer.status() == 0 || answer.status() >= 400);
        }

        boolean accepted() {
            return answer != null && !renewed && !failed();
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
                    : renewed ? "the session had expired, so it was sent again"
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
        private Instant lastAt;
        Attempt(String tag) {
            this.tag = tag;
        }


        void add(Trail.Entry entry) {
            entries.add(entry);
            if (!"response".equals(entry.kind())) {
                rows.add(new Row(entry));
                return;
            }
            Row row = rows.reversed().stream().filter(click -> click.is("click") && !click.renewed
                    && (click.answer == null || click.answer.status() == 401)
                    && Objects.equals(click.step.label(), entry.label())).findFirst().orElse(null);
            if (row == null || row.answer != null) {
                if (row != null) {
                    row.renewed = true;
                }
                row = new Row(row == null ? entry : row.step);
                rows.add(row);
            }
            row.answer = entry;
        }

        JourneyAttempt toResult(List<Trail.Entry> gaps, Instant now) {
            rows.sort(Comparator.comparing(row -> row.answer == null ? row.step.at() : row.answer.at()));
            List<Row> saves = rows.stream().filter(row -> row.is("event")).toList();
            List<Row> saved = rows.stream().filter(row -> row.answer != null && row.answer.requestId() != null
                    && saves.stream().anyMatch(save -> row.answer.requestId().equals(save.step.requestId()))).toList();
            List<Row> failures = rows.stream().filter(Row::failed).toList();
            List<Row> accepted = rows.stream().filter(Row::accepted).toList();
            List<Row> after = saved.isEmpty() ? rows : rows.subList(rows.indexOf(saved.getLast()) + 1, rows.size());
            // A failure is open until the same step is accepted later. The save settles what came before it.
            List<Row> open = failures.stream().filter(row -> after.contains(row) && accepted.stream()
                    .noneMatch(later -> rows.indexOf(later) > rows.indexOf(row) && later.says().equals(row.says()))).toList();
            Row again = after.reversed().stream().filter(Row::accepted).findFirst().orElse(null);

            String says;
            String outcome;
            if (!open.isEmpty()) {
                outcome = "failed";
                says = (saved.isEmpty() ? "" : "saved, then ") + "failed at " + worst(open).quoted()
                        + (saves.isEmpty() || !saved.isEmpty() ? "" : ", and a save not tied to a click was recorded");
            } else if (!saved.isEmpty()) {
                outcome = again != null ? "not-saved" : "completed";
                says = (again != null ? "saved, then " + again.quoted() + " was accepted with no save" : "completed")
                        + (failures.isEmpty() ? "" : ", with a failure at " + worst(failures).quoted());
            } else if (!saves.isEmpty() || !accepted.isEmpty()) {
                outcome = "not-saved";
                says = (failures.isEmpty() ? "" : "failed at " + worst(failures).quoted() + ", then ")
                        + (saves.isEmpty() ? "accepted, but no save was recorded" : "saved by the server, but not tied to a click");
            } else if (Duration.between(lastAt, now).compareTo(QUIET) <= 0) {
                outcome = "in-progress";
                says = "in progress";
            } else {
                outcome = "abandoned";
                says = "stopped after " + rows.getLast().quoted();
            }
            String tone = "completed".equals(outcome) ? "ok" : !open.isEmpty() && worst(open).severity() > 0 && (saves.isEmpty() || !saved.isEmpty()) ? "fail" : "unclear";
            rows.sort(Comparator.comparing(row -> row.step.at()));
            List<JourneyAttempt.Beat> beats = new ArrayList<>(rows.stream().map(row -> row.toBeat(saved.stream()
                    .anyMatch(tied -> tied.answer.requestId().equals(row.step.requestId())))).toList());
            if (saves.isEmpty()) {
                beats.add(new JourneyAttempt.Beat("Saved by the server", "todo", true, null, null, null));
            }
            int missing = gaps.stream().filter(gap -> !gap.at().isBefore(entries.getFirst().at()) && !gap.at().isAfter(lastAt))
                    .mapToInt(Trail.Entry::missing).sum();
            return new JourneyAttempt(tag, Summary.title(tag), outcome, Summary.title(tag) + ": " + says + ".", tone,
                    entries.getFirst().at(), lastAt, missing, entries.stream().map(Trail.Entry::seq).toList(), beats);
        }

        /** The worst failure, the latest of equals. */
        private static Row worst(List<Row> failures) {
            return failures.stream().max(Comparator.comparingInt(Row::severity)
                    .thenComparing(failures::indexOf)).orElseThrow();
        }
    }
}
