package dev.jcari.cues.support;

import static org.junit.jupiter.api.Assertions.assertEquals;

import dev.jcari.cues.ledger.Kind;
import dev.jcari.cues.ledger.Source;
import dev.jcari.cues.ledger.Step;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;

class GapTest {

    private static final Instant AT = Instant.parse("2026-11-03T17:55:00Z");

    private static Step step(String visit, int n) {
        return new Step("4812", n, visit + ":" + n, Source.BROWSER, Kind.VIEW, "/", null, visit, n, null, null, null,
                AT.plusSeconds(n), AT.plusSeconds(n), new byte[32], new byte[32]);
    }

    @Test
    void completeVisitsHaveNoGaps() {
        assertEquals(List.of(), Gap.find(List.of(step("a", 1), step("a", 2), step("b", 1))));
    }

    @Test
    void holesInTheNumberingAreGaps() {
        List<Gap> gaps = Gap.find(List.of(step("a", 1), step("a", 2), step("a", 5)));

        assertEquals(1, gaps.size());
        assertEquals(2, gaps.getFirst().after());
        assertEquals(2, gaps.getFirst().missing());
        assertEquals(AT.plusSeconds(2), gaps.getFirst().at());
    }

    @Test
    void missingFirstStepsAreAGapAfterZero() {
        List<Gap> gaps = Gap.find(List.of(step("a", 3)));

        assertEquals(new Gap("a", 0, 2, AT.plusSeconds(3)), gaps.getFirst());
    }

    @Test
    void stepsArrivingOutOfOrderStillLineUp() {
        assertEquals(List.of(), Gap.find(List.of(step("a", 2), step("a", 1), step("a", 3))));
    }
}
