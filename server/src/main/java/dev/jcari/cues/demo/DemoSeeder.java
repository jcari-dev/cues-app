package dev.jcari.cues.demo;

import dev.jcari.cues.ledger.Kind;
import dev.jcari.cues.ledger.LedgerService;
import dev.jcari.cues.ledger.NewStep;
import dev.jcari.cues.ledger.Source;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * With {@code CUES_DEMO=true}, fills the support view with example accounts so it can be tried
 * before any site is wired up. Example accounts start with {@code demo-}.
 */
@Component
@ConditionalOnProperty(name = "cues.demo", havingValue = "true")
class DemoSeeder implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DemoSeeder.class);

    private final LedgerService ledger;
    private final Clock clock;

    DemoSeeder(LedgerService ledger, Clock clock) {
        this.ledger = ledger;
        this.clock = clock;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (ledger.hasAccount("demo-4812")) {
            return;
        }
        Instant today = clock.instant().truncatedTo(ChronoUnit.DAYS);

        // Answered the exit survey, closed the tab before the final confirm, and was charged at renewal.
        Trail neverConfirmed = new Trail("demo-4812", "visit4812a", today.minus(Duration.ofDays(12)).plus(Duration.ofHours(19)));
        neverConfirmed.view("/account/plan");
        neverConfirmed.click("cancel-subscription", "Cancel subscription", 12);
        neverConfirmed.change("cancel-subscription", "Sorry to see you go. Why are you leaving?", 9);
        neverConfirmed.click("cancel-subscription", "Submit", 8);
        neverConfirmed.event("renewal-charged", "req_9c41", "amount=14.99 USD", Duration.ofDays(10).toSeconds());

        Trail serverFailed = new Trail("demo-3377", "visit3377a", today.minus(Duration.ofDays(1)).plus(Duration.ofHours(15)));
        serverFailed.view("/account/plan");
        serverFailed.click("cancel-subscription", "Cancel subscription", 6);
        serverFailed.change("cancel-subscription", "Sorry to see you go. Why are you leaving?", 4);
        serverFailed.click("cancel-subscription", "Submit", 3);
        serverFailed.click("cancel-subscription", "Confirm cancellation", 5);
        serverFailed.response("cancel-subscription", "Confirm cancellation", 500, "req_8f2a", 1);

        Trail worked = new Trail("demo-7350", "visit7350a", today.minus(Duration.ofDays(9)).plus(Duration.ofHours(11)));
        worked.view("/account/plan");
        worked.click("cancel-subscription", "Cancel subscription", 18);
        worked.change("cancel-subscription", "Sorry to see you go. Why are you leaving?", 7);
        worked.click("cancel-subscription", "Submit", 9);
        worked.click("cancel-subscription", "Confirm cancellation", 4);
        worked.response("cancel-subscription", "Confirm cancellation", 200, "req_51c7", 0);
        worked.event("cancel-subscription", "req_51c7", "ends=end of billing period", 1);
        worked.event("renewal-skipped", null, "reason=subscription cancelled", Duration.ofDays(2).toSeconds());

        Trail withGap = new Trail("demo-2291", "visit2291a", today.minus(Duration.ofDays(2)).plus(Duration.ofHours(20)));
        withGap.view("/account/plan");
        withGap.skip();
        withGap.click("cancel-subscription", "Confirm cancellation", 12);
        withGap.response("cancel-subscription", "Confirm cancellation", 200, "req_c3e0", 1);

        log.info("Added demo accounts demo-4812, demo-3377, demo-7350 and demo-2291");
    }

    /** Writes one visit's steps through the same ledger path as real traffic. */
    private final class Trail {

        private final String account;
        private final String visit;
        private Instant at;
        private int n;

        Trail(String account, String visit, Instant start) {
            this.account = account;
            this.visit = visit;
            this.at = start;
        }

        void view(String path) {
            browser(Kind.VIEW, path, null, null, null, 0);
        }

        void click(String tag, String label, long afterSeconds) {
            browser(Kind.CLICK, tag, label, null, null, afterSeconds);
        }

        void change(String tag, String label, long afterSeconds) {
            browser(Kind.CHANGE, tag, label, null, null, afterSeconds);
        }

        void response(String tag, String label, int status, String requestId, long afterSeconds) {
            browser(Kind.RESPONSE, tag, label, status, requestId, afterSeconds);
        }

        /** Leaves a hole in the numbering, as if a step was lost on the way. */
        void skip() {
            n++;
        }

        void event(String name, String requestId, String detail, long afterSeconds) {
            at = at.plusSeconds(afterSeconds);
            NewStep step = new NewStep("srv:" + visit + "-" + name, Source.SERVER, Kind.EVENT, name, null, null,
                    null, null, requestId, detail, null);
            ledger.append(account, List.of(step), at);
        }

        private void browser(Kind kind, String name, String label, Integer status, String requestId, long afterSeconds) {
            at = at.plusSeconds(afterSeconds);
            n++;
            NewStep step = new NewStep(visit + ":step" + n, Source.BROWSER, kind, name, label, visit, n, status,
                    requestId, null, at);
            ledger.append(account, List.of(step), at.plusSeconds(2));
        }
    }
}
