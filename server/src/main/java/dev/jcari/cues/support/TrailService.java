package dev.jcari.cues.support;

import dev.jcari.cues.client.CuesToken;
import dev.jcari.cues.ingest.Sanitizer;
import dev.jcari.cues.ledger.ChainCheck;
import dev.jcari.cues.ledger.Kind;
import dev.jcari.cues.ledger.Opened;
import dev.jcari.cues.ledger.LedgerService;
import dev.jcari.cues.ledger.NewStep;
import dev.jcari.cues.ledger.Source;
import dev.jcari.cues.ledger.Step;
import dev.jcari.cues.web.ApiException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

/** Builds the support view for one account and records that a rep looked at it. */
@Service
public class TrailService {

    /** A rep who reloads a trail is logged once. */
    static final Duration ACCESS_LOG_INTERVAL = Duration.ofMinutes(10);
    static final String VIEWED = "Viewed this trail";
    static final String DOWNLOADED = "Downloaded the record";
    static final int MAX_RECENT = 8;

    private final LedgerService ledger;
    private final Names names;
    private final Clock clock;

    TrailService(LedgerService ledger, Names names, Clock clock) {
        this.ledger = ledger;
        this.names = names;
        this.clock = clock;
    }

    public Trail trail(TrailQuery query, String rep) {
        requireAccountId(query.account());
        if (ledger.hasAccount(query.account())) {
            logAccess(query.account(), rep);
        }

        List<Step> steps = ledger.steps(query.account(), query.from(), query.to());
        List<Gap> gaps = Gap.find(steps, query.from());
        ChainCheck chain = ledger.verify(query.account());
        List<Trail.Entry> entries = merge(steps, gaps);
        List<JourneyAttempt> journeys = JourneyMatcher.match(entries, clock.instant());
        Summary summary = Summary.of(query.account(), steps,
                entries.stream().filter(entry -> "event".equals(entry.kind())).toList(), gaps, chain, query.zone(), journeys);
        return new Trail(query.account(), query.from(), query.to(), summary, chain,
                ledger.holdOn(query.account()).orElse(null), journeys, entries);
    }

    /** The trail for a downloaded record. Every download is recorded. */
    public Trail record(TrailQuery query, String rep) {
        Trail trail = trail(query, rep);
        if (ledger.hasAccount(query.account())) {
            ledger.append(query.account(), List.of(accessStep(rep, DOWNLOADED)), clock.instant());
        }
        return trail;
    }

    /** Keeps an account's trail from being deleted by retention, or lets retention delete it again. */
    public void hold(String account, boolean held, String rep) {
        requireAccountId(account);
        if (!ledger.hasAccount(account)) {
            throw new ApiException(HttpStatus.NOT_FOUND, "No trail is recorded for this account.");
        }
        ledger.hold(account, held, accessStep(rep, held ? "Put this trail on hold" : "Released the hold"), clock.instant());
    }

    /** The accounts this rep opened lately, from the access log, latest first. */
    public List<Opened> recent(String rep) {
        return ledger.openedBy(Sanitizer.label(rep), MAX_RECENT);
    }

    private void logAccess(String account, String rep) {
        String name = Sanitizer.label(rep);
        Instant now = clock.instant();
        boolean recent = ledger.lastAccess(account, name, VIEWED)
                .map(last -> last.isAfter(now.minus(ACCESS_LOG_INTERVAL)))
                .orElse(false);
        if (!recent) {
            ledger.append(account, List.of(accessStep(rep, VIEWED)), now);
        }
    }

    private static NewStep accessStep(String rep, String what) {
        return new NewStep("access:" + UUID.randomUUID(), Source.SYSTEM, Kind.ACCESS, Sanitizer.label(rep),
                what, null, null, null, null, null, null);
    }

    private static void requireAccountId(String account) {
        if (!CuesToken.ACCOUNT_PATTERN.matcher(account).matches()) {
            throw ApiException.badRequest("Account ids are 1-64 letters, digits, '_', '.', ':' or '-'.");
        }
    }

    /**
     * When each browser step happened, in the order the browser numbered them. A step delivered too late
     * to trust its own time has the time it arrived, which must not put it after a later one.
     */
    private static Map<Long, Instant> times(List<Step> steps) {
        Map<String, Instant> latest = new HashMap<>();
        Map<Long, Instant> times = new HashMap<>();
        steps.stream().filter(step -> step.visit() != null && step.visitN() != null).sorted(Comparator.comparing(Step::visitN))
                .forEach(step -> times.put(step.seq(), latest.merge(step.visit(), step.occurredAt(),
                        (before, own) -> own.isBefore(before) ? before : own)));
        return times;
    }

    /** Puts each gap right after the step it follows, in timeline order. */
    private List<Trail.Entry> merge(List<Step> steps, List<Gap> gaps) {
        Map<String, Gap> gapAfter = new LinkedHashMap<>();
        List<Gap> leading = new ArrayList<>();
        for (Gap gap : gaps) {
            if (gap.after() == 0) {
                leading.add(gap);
            } else {
                gapAfter.put(gap.visit() + "#" + gap.after(), gap);
            }
        }
        List<Trail.Entry> entries = new ArrayList<>(steps.size() + gaps.size());
        Map<Long, Instant> times = times(steps);
        for (Step step : steps) {
            for (Gap gap : List.copyOf(leading)) {
                if (gap.visit().equals(step.visit())) {
                    entries.add(gapEntry(gap));
                    leading.remove(gap);
                }
            }
            entries.add(stepEntry(step, times.getOrDefault(step.seq(), step.occurredAt())));
            Gap after = step.visit() == null ? null : gapAfter.get(step.visit() + "#" + step.visitN());
            if (after != null && step.source() == Source.BROWSER) {
                entries.add(gapEntry(after));
            }
        }
        return entries;
    }

    private Trail.Entry stepEntry(Step step, Instant at) {
        boolean problem = step.kind() == Kind.RESPONSE && step.status() != null && (step.status() == 0 || step.status() >= 400);
        String label = step.kind() == Kind.VIEW ? names.page(step.name())
                : step.kind() == Kind.EVENT && step.label() == null ? names.event(step.name()) : step.label();
        return new Trail.Entry("step", step.seq(), step.kind().dbValue(), step.source().dbValue(), step.name(),
                label, step.status(), step.requestId(), detail(step.detail()), at,
                null, problem);
    }

    private static Trail.Entry gapEntry(Gap gap) {
        return new Trail.Entry("gap", null, "gap", "system", "Recording gap", null, null, null, Map.of(), gap.at(),
                gap.missing(), true);
    }

    private static Map<String, String> detail(String encoded) {
        if (encoded == null) {
            return Map.of();
        }
        Map<String, String> detail = new LinkedHashMap<>();
        for (String line : encoded.split("\n")) {
            int split = line.indexOf('=');
            if (split > 0) {
                detail.put(line.substring(0, split), line.substring(split + 1));
            }
        }
        return detail;
    }

    /** What the rep asked for. {@code to} is exclusive. */
    public record TrailQuery(String account, Instant from, Instant to, ZoneId zone) {
    }
}
