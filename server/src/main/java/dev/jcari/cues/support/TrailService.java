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
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

/** Builds the support view for one account and records that a rep looked at it. */
@Service
public class TrailService {

    /** A rep who keeps a trail open while searching is logged once, not on every keystroke. */
    static final Duration ACCESS_LOG_INTERVAL = Duration.ofMinutes(10);
    static final String VIEWED = "Viewed this trail";
    static final String DOWNLOADED = "Downloaded the record";
    static final int MAX_SEARCH_CHARS = 100;
    static final int MAX_RECENT = 8;

    private final LedgerService ledger;
    private final JourneyCatalog catalog;
    private final Clock clock;

    TrailService(LedgerService ledger, JourneyCatalog catalog, Clock clock) {
        this.ledger = ledger;
        this.catalog = catalog;
        this.clock = clock;
    }

    public Trail trail(TrailQuery query, String rep) {
        requireAccountId(query.account());
        if (query.search() != null && query.search().length() > MAX_SEARCH_CHARS) {
            throw ApiException.badRequest("Search text can be at most " + MAX_SEARCH_CHARS + " characters.");
        }
        if (ledger.hasAccount(query.account())) {
            logAccess(query.account(), rep);
        }

        List<Step> steps = ledger.steps(query.account(), query.from(), query.to());
        List<Gap> gaps = Gap.find(steps);
        ChainCheck chain = ledger.verify(query.account());
        List<Trail.Entry> entries = merge(steps, gaps);
        List<JourneyAttempt> journeys = JourneyMatcher.match(entries, catalog.journeys(), clock.instant());
        Summary summary = Summary.of(query.account(), steps, gaps, chain, query.zone(), journeys);
        int total = entries.size();
        if (query.search() != null && !query.search().isBlank()) {
            Set<Long> matches = ledger.search(query.account(), query.from(), query.to(), query.search().strip());
            entries = entries.stream().filter(entry -> entry.seq() != null && matches.contains(entry.seq())).toList();
        }
        if (query.problemsOnly()) {
            entries = entries.stream().filter(Trail.Entry::problem).toList();
        }
        return new Trail(query.account(), query.from(), query.to(), summary, chain,
                ledger.holdOn(query.account()).orElse(null), journeys, entries, total);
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
        for (Step step : steps) {
            for (Gap gap : List.copyOf(leading)) {
                if (gap.visit().equals(step.visit())) {
                    entries.add(gapEntry(gap));
                    leading.remove(gap);
                }
            }
            entries.add(stepEntry(step));
            Gap after = step.visit() == null ? null : gapAfter.get(step.visit() + "#" + step.visitN());
            if (after != null && step.source() == Source.BROWSER) {
                entries.add(gapEntry(after));
            }
        }
        return entries;
    }

    private Trail.Entry stepEntry(Step step) {
        boolean problem = Summary.isFailure(step) || (step.kind() == Kind.RESPONSE && step.status() != null && step.status() >= 400);
        boolean minor = step.kind() == Kind.VIEW || step.kind() == Kind.ACCESS;
        String label = step.kind() == Kind.VIEW ? catalog.pageName(step.name())
                : step.kind() == Kind.EVENT && step.label() == null ? catalog.eventLabel(step.name()) : step.label();
        return new Trail.Entry("step", step.seq(), step.kind().dbValue(), step.source().dbValue(), step.name(),
                label, step.status(), step.requestId(), detail(step.detail()), step.occurredAt(),
                step.receivedAt(), step.visit(), step.visitN(), null, problem, minor);
    }

    private static Trail.Entry gapEntry(Gap gap) {
        return new Trail.Entry("gap", null, "gap", "system", "Recording gap", null, null, null, Map.of(), gap.at(),
                null, gap.visit(), gap.after(), gap.missing(), true, false);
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
    public record TrailQuery(String account, Instant from, Instant to, String search, boolean problemsOnly, ZoneId zone) {
    }
}
