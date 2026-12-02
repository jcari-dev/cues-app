package dev.jcari.cues.support;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Groups one account's timeline into attempts at each journey, using fixed rules:
 * <ul>
 *   <li>clicks, field changes and answers under one {@code data-cues} name are one journey;</li>
 *   <li>an answer belongs to the click whose label it carries;</li>
 *   <li>30 quiet minutes end an attempt, and so does a new answered request after it was saved;</li>
 *   <li>the server event with the same name completes it. The event belongs to the request whose id it
 *   carries, whichever arrives first, since the browser sends its steps seconds later. Without a
 *   matching id it must fit by time, and it never completes an attempt with a failure the server sent;</li>
 *   <li>otherwise it failed if a step failed and the same step did not work later, is "not-saved" if the server accepted the
 *   last click, and is "abandoned" if nothing came after the last click.</li>
 * </ul>
 */
final class JourneyMatcher {

    static final Duration QUIET = Duration.ofMinutes(30);
    /** How far an unmatched server event may be from a click with no answer, for slow requests and clock differences. */
    static final Duration LOST_ANSWER = Duration.ofMinutes(1);

    private final List<Attempt> attempts = new ArrayList<>();
    private final Map<String, Attempt> latest = new HashMap<>();
    /** The requests the browser saw answered, by name and id. */
    private final Set<String> answeredIds = new HashSet<>();

    private JourneyMatcher() {
    }

    static List<JourneyAttempt> match(List<Trail.Entry> entries, Instant now) {
        return new JourneyMatcher().run(entries, now);
    }

    private List<JourneyAttempt> run(List<Trail.Entry> entries, Instant now) {
        for (Trail.Entry entry : entries) {
            if (isResponse(entry) && entry.requestId() != null) {
                answeredIds.add(request(entry));
            }
        }
        for (Trail.Entry entry : besideTheirRequest(entries)) {
            if (isAction(entry)) {
                onAction(entry);
            } else if (isResponse(entry)) {
                onResponse(entry);
            } else if (isEvent(entry)) {
                onEvent(entry);
            } else if ("gap".equals(entry.type())) {
                Attempt open = newestOpen(entry.at());
                if (open != null) {
                    open.entries.add(entry);
                    open.missing += entry.missing() == null ? 0 : entry.missing();
                }
            }
        }
        claimLeftovers(entries);
        return attempts.stream().map(attempt -> attempt.toResult(now))
                .sorted(Comparator.comparing(JourneyAttempt::endedAt)).toList();
    }

    private void onAction(Trail.Entry entry) {
        Attempt open = open(entry.name(), entry.at());
        if (open == null) {
            start(entry.name()).entries.add(entry);
        } else if (open.saved != null) {
            // After the save, clicks such as "Close" are part of it, unless an answer shows they started something.
            open.tail.add(entry);
        } else {
            open.entries.add(entry);
        }
    }

    private void onResponse(Trail.Entry entry) {
        Attempt open = open(entry.name(), entry.at());
        if (open == null) {
            return;
        }
        boolean ofTail = open.saved != null && !Objects.equals(open.saved.requestId(), entry.requestId())
                && open.tail.stream().anyMatch(click -> entry.label() == null || entry.label().equals(click.label()));
        (ofTail ? splitTail(open) : open).entries.add(entry);
    }

    private void onEvent(Trail.Entry entry) {
        Attempt open = open(entry.name(), entry.at());
        boolean matched = answeredIds.contains(request(entry));
        if (open == null) {
            return;
        }
        if (open.saved == null && (matched || open.fits(entry))) {
            open.save(entry);
        } else if (open.saved != null && matched && !open.tail.isEmpty() && !entry.requestId().equals(open.saved.requestId())) {
            splitTail(open).save(entry);
        }
    }

    /** Gives attempts the events that arrived before their clicks, and notes saves that fit no attempt. */
    private void claimLeftovers(List<Trail.Entry> entries) {
        Set<Long> claimed = new HashSet<>();
        attempts.forEach(attempt -> attempt.entries.forEach(entry -> claimed.add(entry.seq())));
        for (int i = 0; i < attempts.size(); i++) {
            Attempt attempt = attempts.get(i);
            Instant next = attempts.subList(i + 1, attempts.size()).stream().filter(later -> later.tag.equals(attempt.tag))
                    .map(Attempt::startedAt).findFirst().orElse(Instant.MAX);
            for (Trail.Entry entry : entries) {
                if (attempt.saved != null || !isEvent(entry) || !entry.name().equals(attempt.tag)
                        || claimed.contains(entry.seq()) || !entry.at().isBefore(next)) {
                    continue;
                }
                if (!answeredIds.contains(request(entry)) && attempt.fits(entry)) {
                    claimed.add(entry.seq());
                    attempt.save(entry);
                } else if (attempt.laterSave == null && !entry.at().isBefore(attempt.startedAt())) {
                    attempt.laterSave = entry.at();
                }
            }
        }
    }

    private Attempt start(String tag) {
        Attempt attempt = new Attempt(tag);
        attempts.add(attempt);
        latest.put(tag, attempt);
        return attempt;
    }

    private Attempt splitTail(Attempt saved) {
        Attempt attempt = start(saved.tag);
        attempt.entries.addAll(saved.tail);
        saved.tail.clear();
        return attempt;
    }

    private Attempt open(String tag, Instant at) {
        Attempt attempt = latest.get(tag);
        return attempt != null && Duration.between(attempt.lastAt(), at).compareTo(QUIET) <= 0 ? attempt : null;
    }

    private Attempt newestOpen(Instant at) {
        for (int i = attempts.size() - 1; i >= 0; i--) {
            if (attempts.get(i).saved == null && open(attempts.get(i).tag, at) == attempts.get(i)) {
                return attempts.get(i);
            }
        }
        return null;
    }

    /** The entries with each server event moved to just before the browser's answer to the same request. */
    private List<Trail.Entry> besideTheirRequest(List<Trail.Entry> entries) {
        Map<String, List<Trail.Entry>> events = new HashMap<>();
        for (Trail.Entry entry : entries) {
            if (isEvent(entry) && answeredIds.contains(request(entry))) {
                events.computeIfAbsent(request(entry), id -> new ArrayList<>()).add(entry);
            }
        }
        List<Trail.Entry> ordered = new ArrayList<>(entries.size());
        for (Trail.Entry entry : entries) {
            if (isResponse(entry) && events.containsKey(request(entry))) {
                ordered.addAll(events.remove(request(entry)));
            }
            if (!isEvent(entry) || !answeredIds.contains(request(entry))) {
                ordered.add(entry);
            }
        }
        return ordered;
    }

    private static String request(Trail.Entry entry) {
        return entry.name() + " " + entry.requestId();
    }

    private static boolean isAction(Trail.Entry entry) {
        return "click".equals(entry.kind()) || "change".equals(entry.kind());
    }

    private static boolean isResponse(Trail.Entry entry) {
        return "response".equals(entry.kind());
    }

    private static boolean isEvent(Trail.Entry entry) {
        return "event".equals(entry.kind());
    }

    private static boolean isFailure(Trail.Entry entry) {
        return entry.status() != null && (entry.status() == 0 || entry.status() >= 400);
    }

    private static boolean isRefusal(Trail.Entry entry) {
        return entry.status() != null && entry.status() >= 400 && entry.status() < 500;
    }

    static String failureReason(int status) {
        return status == 0 ? "the request never reached the server"
                : status < 500 ? "the server refused it with error " + status
                : "the server failed with error " + status;
    }

    private static String quoted(Trail.Entry entry) {
        boolean click = "click".equals(entry.kind());
        return entry.label() == null ? (click ? "a button" : "a field") : quote(entry.label());
    }

    private static String quote(String label) {
        return "“" + label + "”";
    }

    private static String says(Trail.Entry entry) {
        return ("click".equals(entry.kind()) ? "Clicked " : "Changed ") + quoted(entry);
    }

    private static final class Attempt {

        final String tag;
        final List<Trail.Entry> entries = new ArrayList<>();
        /** Clicks after the save that have had no answer. */
        final List<Trail.Entry> tail = new ArrayList<>();
        Trail.Entry saved;
        Instant laterSave;
        int missing;

        Attempt(String tag) {
            this.tag = tag;
        }

        void save(Trail.Entry event) {
            saved = event;
            entries.add(event);
        }

        Instant startedAt() {
            return entries.getFirst().at();
        }

        Instant lastAt() {
            return tail.isEmpty() ? entries.getLast().at() : tail.getLast().at();
        }

        /** Whether a save without a matching request id can belong here, going by time. */
        boolean fits(Trail.Entry event) {
            Reading reading = new Reading(entries);
            if (reading.clicked == null) {
                return false;
            }
            Beat failed = reading.failed;
            if (failed != null && failed.answer.status() != 0 && (reading.answered || !failed.says.equals(reading.clicked.says))) {
                return false;
            }
            Beat accepted = reading.accepted;
            boolean otherRequest = accepted != null && event.requestId() != null && accepted.answer.requestId() != null;
            if (reading.answered && failed == null && otherRequest) {
                return false;
            }
            Duration window = accepted != null && !otherRequest ? QUIET : LOST_ANSWER;
            return !event.at().isBefore(reading.clicked.at.minus(LOST_ANSWER)) && !event.at().isAfter(lastAt().plus(window));
        }

        JourneyAttempt toResult(Instant now) {
            int beforeTail = new Reading(entries).beats.size();
            List<Trail.Entry> all = new ArrayList<>(entries);
            all.addAll(tail);
            Reading reading = new Reading(all);
            Beat failed = reading.failed;
            String outcome = saved != null ? "completed"
                    : failed != null ? "failed"
                    : Duration.between(lastAt(), now).compareTo(QUIET) <= 0 ? "in-progress"
                    : reading.answered ? "not-saved" : "abandoned";
            Beat about = failed != null ? failed : reading.clicked != null ? reading.clicked : reading.beats.getLast();
            int tries = reading.beats.stream().filter(beat -> beat.says.equals(about.says)).mapToInt(beat -> beat.tries).sum();
            List<JourneyAttempt.Beat> shown = new ArrayList<>(reading.beats.stream().map(Beat::toResult).toList());
            shown.add(saved != null ? Math.min(beforeTail, shown.size()) : shown.size(),
                    new JourneyAttempt.Beat("Saved by the server", saved != null ? "done" : "todo", true,
                            saved != null ? saved.at() : null, 1, saved != null ? saved.requestId() : null, null));
            return new JourneyAttempt(tag, Names.title(tag), outcome, about.quoted, about.says, about.at, tries,
                    startedAt(), lastAt(), about.answer == null ? null : about.answer.requestId(),
                    failed == null ? null : new JourneyAttempt.Failure(failed.answer.status(), failed.answer.requestId(), failureReason(failed.answer.status())),
                    reading.accepted == null ? null : reading.accepted.quoted,
                    laterSave, missing, all.stream().map(Trail.Entry::seq).filter(Objects::nonNull).distinct().toList(), shown);
        }
    }

    /** What some entries of one attempt say, in order. */
    private static final class Reading {

        final List<Beat> beats = new ArrayList<>();
        /** The latest click. */
        Beat clicked;
        /** The step that failed and did not work later. */
        Beat failed;
        /** The latest step the server accepted. */
        Beat accepted;
        /** Whether the latest click has an answer. */
        boolean answered;

        Reading(List<Trail.Entry> entries) {
            for (Trail.Entry entry : entries) {
                if (isAction(entry)) {
                    onAction(entry);
                } else if (isResponse(entry) && clicked != null) {
                    onAnswer(entry);
                }
            }
        }

        private void onAction(Trail.Entry entry) {
            if (beats.isEmpty() || !beats.getLast().says.equals(says(entry))) {
                beats.add(new Beat(entry));
            } else {
                beats.getLast().tries++;
                beats.getLast().at = entry.at();
            }
            if ("click".equals(entry.kind())) {
                clicked = beats.getLast();
                answered = false;
            }
        }

        private void onAnswer(Trail.Entry entry) {
            Beat beat = entry.label() == null ? clicked : beats.reversed().stream()
                    .filter(earlier -> earlier.says.equals("Clicked " + quote(entry.label()))).findFirst().orElse(clicked);
            beat.answer = entry;
            answered |= beat == clicked;
            if (isFailure(entry)) {
                // A refusal of another step never takes the place of a server fault.
                if (failed == null || failed == beat || !isRefusal(entry) || isRefusal(failed.answer)) {
                    failed = beat;
                }
            } else {
                accepted = beat;
                // Two buttons without a label cannot be told apart, so one never clears the other.
                if (failed != null && !failed.quoted.equals("a button") && failed.says.equals(beat.says)) {
                    failed = null;
                }
            }
        }
    }

    private static final class Beat {

        final String says;
        final String quoted;
        Instant at;
        int tries = 1;
        Trail.Entry answer;

        Beat(Trail.Entry entry) {
            this.says = says(entry);
            this.quoted = quoted(entry);
            this.at = entry.at();
        }

        JourneyAttempt.Beat toResult() {
            String error = answer != null && isFailure(answer) ? failureReason(answer.status()) : null;
            return new JourneyAttempt.Beat(says, error == null ? "done" : "failed", false, at, tries,
                    answer == null ? null : answer.requestId(), error);
        }
    }
}
