package dev.jcari.cues.support;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.jcari.cues.ledger.ChainCheck;
import dev.jcari.cues.ledger.Kind;
import dev.jcari.cues.ledger.Source;
import dev.jcari.cues.ledger.Step;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class SummaryTest {

    private static final ZoneId UTC = ZoneId.of("UTC");
    private static final ChainCheck INTACT = new ChainCheck(true, 3, null, null);
    private static final Instant START = Instant.parse("2026-11-03T17:55:00Z");

    private final List<Step> steps = new ArrayList<>();

    private void add(Kind kind, String name, String label, Integer status, int n) {
        Instant at = START.plusSeconds(n);
        steps.add(new Step("4812", steps.size() + 1, "v:" + n, Source.BROWSER, kind, name, label, "visit1", n,
                status, kind == Kind.RESPONSE ? "req_8f2a" : null, null, at, at, new byte[32], new byte[32]));
    }

    private Summary summary() {
        return Summary.of("4812", steps, List.of(), Gap.find(steps, Instant.EPOCH), INTACT, UTC, List.of());
    }

    @Test
    void withoutATaggedActionTheVerdictSaysSo() {
        add(Kind.VIEW, "/account/plan", null, null, 1);

        assertEquals("unclear", summary().tone());
        assertEquals("No tagged actions in this period.", summary().title());
    }

    @Test
    void missingStepsAreMentioned() {
        add(Kind.VIEW, "/account/plan", null, null, 1);
        add(Kind.CLICK, "cancel-confirm", null, null, 3);
        add(Kind.RESPONSE, "cancel-confirm", null, 200, 4);

        Summary summary = summary();

        assertTrue(summary.detail().endsWith("1 step is missing from this trail, so part of it is unknown."));
        assertEquals("partly", summary.facts().get(2).state());
    }

    @Test
    void brokenChainOverridesTheVerdict() {
        add(Kind.CLICK, "cancel-confirm", null, null, 1);
        add(Kind.RESPONSE, "cancel-confirm", null, 200, 2);

        Summary summary = Summary.of("4812", steps, List.of(), List.of(),
                new ChainCheck(false, 1, 2L, "Step 2 was changed after it was recorded."), UTC, List.of());

        assertEquals("fail", summary.tone());
        assertEquals("This trail failed its integrity check.", summary.title());
        assertTrue(summary.ticket().endsWith("Evidence chain BROKEN."));
    }

    @Test
    void emptyTrailSaysSo() {
        assertEquals("No steps were recorded in this period.", summary().title());
    }
}
