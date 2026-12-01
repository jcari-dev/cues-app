package dev.jcari.cues.support;

import dev.jcari.cues.ledger.FailureGroup;
import dev.jcari.cues.ledger.LedgerService;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import org.springframework.stereotype.Service;

/**
 * Actions that failed for customers lately, across all accounts, so support sees a broken
 * button before the tickets pile up. Only server errors and requests with no answer count: a
 * refusal (4xx) is usually the customer's input, not a fault.
 */
@Service
public class Alerts {

    static final Duration WINDOW = Duration.ofDays(7);
    static final int MAX_ALERTS = 10;

    private final LedgerService ledger;
    private final Clock clock;

    Alerts(LedgerService ledger, Clock clock) {
        this.ledger = ledger;
        this.clock = clock;
    }

    public List<Alert> recent() {
        Instant since = clock.instant().minus(WINDOW);
        return ledger.failures(since, MAX_ALERTS).stream().map(group -> alert(group, since)).toList();
    }

    private Alert alert(FailureGroup group, Instant since) {
        String action = "“" + ledger.lastClickLabel(group.tag(), since).orElse(group.tag()) + "”";
        boolean noAnswer = group.status() == 0;
        String customers = group.accounts() == 1 ? "1 customer" : group.accounts() + " customers";
        return new Alert(group.tag(),
                noAnswer ? action + " got no answer for " + customers : action + " failed for " + customers,
                noAnswer
                        ? "The browser got no reply." + (group.accounts() == 1 ? " For one customer, this is often their own connection." : "")
                        : "The server failed. Latest error: " + group.status() + ".",
                noAnswer ? "warn" : "fail",
                group.accounts(), group.firstAt(), group.lastAt(), group.example());
    }

    /** One failing action. {@code example} is the account with the latest failure. */
    public record Alert(String tag, String title, String detail, String tone, int accounts, Instant firstAt,
            Instant lastAt, String example) {
    }
}
