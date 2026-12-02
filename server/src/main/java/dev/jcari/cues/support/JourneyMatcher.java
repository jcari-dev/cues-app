package dev.jcari.cues.support;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Groups one account's timeline into attempts at each journey, using fixed rules:
 * <ul>
 *   <li>an attempt starts at the journey's first tag and only moves forward in order;</li>
 *   <li>it fails when a request it started never reaches the server or gets a 4xx or 5xx answer;</li>
 *   <li>clicking the failed step again reopens the same attempt and counts another try;</li>
 *   <li>it ends after 30 quiet minutes or when the journey starts over: as "not-saved" when the server
 *   accepted the last request but the server step that should follow was never recorded, otherwise as
 *   "abandoned";</li>
 *   <li>a server event belongs to the request whose id it carries, whichever arrives first, since the
 *   browser sends its steps seconds later. When the answer was lost, an event recorded around the last
 *   click completes the attempt.</li>
 * </ul>
 */
final class JourneyMatcher {

    static final Duration ABANDON_AFTER = Duration.ofMinutes(30);
    /** A response this soon after an attempt closed still belongs to it. */
    static final Duration LATE_RESPONSE = Duration.ofMinutes(1);

    /** How far a lost answer's server event may be from the last click, for slow requests and clock differences. */
    static final Duration LOST_ANSWER = Duration.ofMinutes(1);

    private JourneyMatcher() {
    }

    static List<JourneyAttempt> match(List<Trail.Entry> entries, List<Journey> journeys, Instant now) {
        if (journeys.isEmpty()) {
            return List.of();
        }
        List<Attempt> attempts = new ArrayList<>();
        Map<String, Attempt> open = new HashMap<>();

        for (Trail.Entry entry : besideTheirRequest(entries)) {
            for (Journey journey : journeys) {
                Attempt current = open.get(journey.id());
                if (current != null && Duration.between(current.lastAt(), entry.at()).compareTo(ABANDON_AFTER) > 0) {
                    current.close(current.quietOutcome(), open);
                }
                Attempt active = open.get(journey.id());
                List<Journey.Step> steps = journey.steps();

                if (steps.getFirst().matches(entry)) {
                    if (active != null) {
                        active.close(active.quietOutcome(), open);
                    }
                    Attempt started = new Attempt(journey);
                    started.add(entry);
                    started.reached = 1;
                    attempts.add(started);
                    open.put(journey.id(), started);
                    continue;
                }
                if (active != null && active.reached < steps.size() && steps.get(active.reached).matches(entry)) {
                    active.add(entry);
                    active.reached++;
                    if (active.reached == steps.size()) {
                        active.close("completed", open);
                    }
                    continue;
                }
                Attempt last = lastOf(attempts, journey);
                if (active == null && last != null && "failed".equals(last.outcome)
                        && steps.get(last.reached - 1).tag() != null
                        && steps.get(last.reached - 1).matches(entry)) {
                    last.outcome = null;
                    last.failure = null;
                    last.add(entry);
                    open.put(journey.id(), last);
                    continue;
                }
                if ("response".equals(entry.kind()) && journey.hasTag(entry.name())) {
                    Attempt owner = active != null ? active
                            : last != null && Duration.between(last.lastAt(), entry.at()).compareTo(LATE_RESPONSE) < 0 ? last
                            : null;
                    if (owner != null) {
                        owner.add(entry);
                        if (isFailure(entry)) {
                            owner.failure = entry;
                            if (!"completed".equals(owner.outcome)) {
                                owner.close("failed", open);
                            }
                        }
                    }
                    continue;
                }
                if ("change".equals(entry.kind()) && active != null && active == newest(open)) {
                    active.add(entry);
                    continue;
                }
                if ("gap".equals(entry.type()) && active != null) {
                    active.add(entry);
                    active.missing += entry.missing() == null ? 0 : entry.missing();
                }
            }
        }
        claimServerSteps(attempts, entries, open);
        for (Attempt attempt : List.copyOf(open.values())) {
            attempt.outcome = Duration.between(attempt.lastAt(), now).compareTo(ABANDON_AFTER) > 0 ? attempt.quietOutcome() : "in-progress";
        }
        return attempts.stream().map(Attempt::toResult).toList();
    }

    /** The entries with each server event moved to just before the browser's answer to the same request. */
    private static List<Trail.Entry> besideTheirRequest(List<Trail.Entry> entries) {
        Set<String> answered = new HashSet<>();
        Map<String, List<Trail.Entry>> events = new HashMap<>();
        for (Trail.Entry entry : entries) {
            if (entry.requestId() == null) {
                continue;
            }
            if ("response".equals(entry.kind())) {
                answered.add(entry.requestId());
            } else if ("event".equals(entry.kind())) {
                events.computeIfAbsent(entry.requestId(), id -> new ArrayList<>()).add(entry);
            }
        }
        List<Trail.Entry> ordered = new ArrayList<>(entries.size());
        for (Trail.Entry entry : entries) {
            boolean moved = "event".equals(entry.kind()) && answered.contains(entry.requestId());
            if (moved) {
                continue;
            }
            if ("response".equals(entry.kind()) && entry.requestId() != null && events.containsKey(entry.requestId())) {
                ordered.addAll(events.remove(entry.requestId()));
            }
            ordered.add(entry);
        }
        return ordered;
    }

    /**
     * Gives an attempt whose answer was lost the server event recorded around its last click. An
     * attempt that got any answer is left alone, so a later save by someone else never hides a failure.
     */
    private static void claimServerSteps(List<Attempt> attempts, List<Trail.Entry> entries, Map<String, Attempt> open) {
        Set<Long> claimed = new HashSet<>();
        Set<String> answeredIds = new HashSet<>();
        entries.stream().filter(entry -> "response".equals(entry.kind()) && entry.requestId() != null)
                .forEach(entry -> answeredIds.add(entry.requestId()));
        attempts.forEach(attempt -> attempt.entries.forEach(entry -> claimed.add(entry.seq())));
        for (int i = 0; i < attempts.size(); i++) {
            Attempt attempt = attempts.get(i);
            List<Journey.Step> steps = attempt.journey.steps();
            if (attempt.reached == steps.size() || attempt.answered()) {
                continue;
            }
            Instant from = attempt.lastAt(steps.get(attempt.reached - 1)).minus(LOST_ANSWER);
            Instant until = attempt.lastAt().plus(LOST_ANSWER);
            for (Attempt later : attempts.subList(i + 1, attempts.size())) {
                Instant started = later.entries.getFirst().at();
                if (later.journey == attempt.journey && started.isBefore(until)) {
                    until = started;
                }
            }
            for (Trail.Entry entry : entries) {
                if (attempt.reached < steps.size() && steps.get(attempt.reached).server() != null
                        && steps.get(attempt.reached).matches(entry) && !claimed.contains(entry.seq())
                        && !answeredIds.contains(entry.requestId())
                        && !entry.at().isBefore(from) && entry.at().isBefore(until)) {
                    claimed.add(entry.seq());
                    attempt.add(entry);
                    attempt.reached++;
                    if (attempt.reached == steps.size()) {
                        attempt.outcome = "completed";
                        open.remove(attempt.journey.id(), attempt);
                    }
                }
            }
        }
    }

    static boolean isFailure(Trail.Entry entry) {
        return "response".equals(entry.kind()) && entry.status() != null && (entry.status() == 0 || entry.status() >= 400);
    }

    static String failureReason(int status) {
        return status == 0 ? "the request never reached the server"
                : status < 500 ? "the server refused it with error " + status
                : "the server failed with error " + status;
    }

    /** The open attempt that started last, so a field change belongs to one journey only. */
    private static Attempt newest(Map<String, Attempt> open) {
        Attempt newest = null;
        for (Attempt attempt : open.values()) {
            if (newest == null || attempt.entries.getFirst().at().isAfter(newest.entries.getFirst().at())) {
                newest = attempt;
            }
        }
        return newest;
    }

    private static Attempt lastOf(List<Attempt> attempts, Journey journey) {
        for (int i = attempts.size() - 1; i >= 0; i--) {
            if (attempts.get(i).journey == journey) {
                return attempts.get(i);
            }
        }
        return null;
    }

    private static final class Attempt {

        final Journey journey;
        final List<Trail.Entry> entries = new ArrayList<>();
        int reached;
        int missing;
        String outcome;
        Trail.Entry failure;

        Attempt(Journey journey) {
            this.journey = journey;
        }

        void add(Trail.Entry entry) {
            entries.add(entry);
        }

        Instant lastAt() {
            return entries.getLast().at();
        }

        Instant lastAt(Journey.Step step) {
            return entries.stream().filter(step::matches).reduce((first, second) -> second).map(Trail.Entry::at).orElse(lastAt());
        }

        /** Whether the server's answer to the last step it reached is known. */
        boolean answered() {
            String tag = journey.steps().get(reached - 1).tag();
            return entries.stream().anyMatch(entry -> "response".equals(entry.kind()) && entry.name().equals(tag)
                    && entry.status() != null && entry.status() != 0);
        }

        /** How an attempt that went quiet ended: the server accepted the last request but never recorded the result, or not. */
        String quietOutcome() {
            List<Journey.Step> steps = journey.steps();
            String lastTag = steps.get(reached - 1).tag();
            boolean accepted = lastTag != null && steps.get(reached).server() != null && entries.stream().anyMatch(entry ->
                    "response".equals(entry.kind()) && lastTag.equals(entry.name()) && entry.status() != null && entry.status() > 0 && entry.status() < 400);
            return accepted ? "not-saved" : "abandoned";
        }

        void close(String result, Map<String, Attempt> open) {
            outcome = result;
            open.remove(journey.id());
        }

        JourneyAttempt toResult() {
            List<Journey.Step> steps = journey.steps();
            List<JourneyAttempt.Beat> beats = new ArrayList<>(steps.size());
            int tries = 1;
            for (int i = 0; i < steps.size(); i++) {
                Journey.Step step = steps.get(i);
                List<Trail.Entry> hits = entries.stream().filter(step::matches).toList();
                Trail.Entry last = hits.isEmpty() ? null : hits.getLast();
                boolean happened = i < reached;
                boolean failedHere = "failed".equals(outcome) && i == reached - 1;
                if (i == reached - 1) {
                    tries = Math.max(1, hits.size());
                }
                beats.add(new JourneyAttempt.Beat(step.says(), failedHere ? "failed" : happened ? "done" : "todo",
                        step.server() != null, happened && last != null ? last.at() : null, hits.size(),
                        last != null ? last.requestId() : null));
            }
            String requestId = null;
            for (Trail.Entry entry : entries) {
                if (entry.requestId() != null) {
                    requestId = entry.requestId();
                }
            }
            JourneyAttempt.Failure failed = failure == null ? null
                    : new JourneyAttempt.Failure(failure.status(), failure.requestId(), failureReason(failure.status()));
            List<Long> seqs = entries.stream().map(Trail.Entry::seq).filter(seq -> seq != null).distinct().toList();
            return new JourneyAttempt(journey.id(), journey.name(), outcome, reached, tries,
                    entries.getFirst().at(), lastAt(), requestId, failed, missing, seqs, beats);
        }
    }
}
