package dev.jcari.cues.support;

import dev.jcari.cues.ledger.Kind;
import dev.jcari.cues.ledger.Source;
import dev.jcari.cues.ledger.Step;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Steps the browser numbered but the server never received, found from holes in each visit's
 * numbering. Found at read time, so steps that arrive late close the gap.
 *
 * @param after the last step number received before the hole, or 0 if the visit's first steps are missing
 * @param at when the step before the hole happened, or the first received step if none came before
 */
public record Gap(String visit, int after, int missing, Instant at) {

    static List<Gap> find(List<Step> steps) {
        Map<String, TreeMap<Integer, Step>> byVisit = new LinkedHashMap<>();
        for (Step step : steps) {
            if (step.source() == Source.BROWSER && step.visit() != null && step.visitN() != null
                    && step.kind() != Kind.ACCESS) {
                byVisit.computeIfAbsent(step.visit(), v -> new TreeMap<>()).putIfAbsent(step.visitN(), step);
            }
        }
        List<Gap> gaps = new ArrayList<>();
        byVisit.forEach((visit, numbered) -> {
            int previous = 0;
            Instant previousAt = null;
            for (Map.Entry<Integer, Step> entry : numbered.entrySet()) {
                int n = entry.getKey();
                if (n > previous + 1) {
                    Instant at = previousAt != null ? previousAt : entry.getValue().occurredAt();
                    gaps.add(new Gap(visit, previous, n - previous - 1, at));
                }
                previous = n;
                previousAt = entry.getValue().occurredAt();
            }
        });
        return gaps;
    }

    static int totalMissing(List<Gap> gaps) {
        return gaps.stream().mapToInt(Gap::missing).sum();
    }
}
