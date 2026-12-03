package dev.jcari.cues.support;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.jcari.cues.ledger.ChainCheck;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Random;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

class JourneyMatcherTest {

    private static final String TAG = "cancel-subscription";
    private static final Instant START = Instant.parse("2026-11-20T19:54:00Z");
    private static final Instant LATER = START.plusSeconds(120 * 60);

    private final List<Trail.Entry> entries = new ArrayList<>();

    private void step(String kind, String name, String label, Integer status, String requestId, long at) {
        entries.add(new Trail.Entry("step", (long) entries.size() + 1, kind, "event".equals(kind) ? "server" : "browser", name, label,
                status, requestId, Map.of(), START.plusSeconds(at), null, false));
    }

    private void click(String label, long at) {
        step("click", TAG, label, null, null, at);
    }

    private void answer(String label, int status, String requestId, long at) {
        step("response", TAG, label, status, requestId, at);
    }

    private void saved(String requestId, long at) {
        step("event", TAG, null, null, requestId, at);
    }

    private List<JourneyAttempt> attempts() {
        return JourneyMatcher.match(entries, LATER);
    }

    private JourneyAttempt only() {
        assertEquals(1, attempts().size());
        return attempts().getFirst();
    }

    private void assertVerdict(String outcome, String title) {
        assertEquals("Cancel subscription: " + title + ".", only().title());
        assertEquals(outcome, only().outcome());
    }

    private Summary summary() {
        return Summary.of("4812", List.of(), entries.stream().filter(entry -> "event".equals(entry.kind())).toList(), List.of(),
                new ChainCheck(true, 0, null, null), ZoneId.of("UTC"), attempts());
    }

    @Test
    void theSaveOfTheAnsweredRequestCompletesIt() {
        step("view", "/account/plan", null, null, null, 0);
        click("Cancel subscription", 2);
        step("change", TAG, "Why are you leaving?", null, null, 5);
        click("Confirm", 9);
        saved("req_1", 10);
        answer("Confirm", 200, "req_1", 11);

        assertVerdict("completed", "completed");
        assertEquals("ok", only().tone());
        assertEquals(List.of("Clicked “Cancel subscription”", "Changed “Why are you leaving?”", "Clicked “Confirm”", "Saved by the server"),
                only().beats().stream().map(JourneyAttempt.Beat::says).toList());
        assertEquals(List.of(2L, 3L, 4L, 6L, 5L), only().seqs());
        assertEquals("Clicked “Confirm” on Nov 20 at 7:54:09 PM: the server accepted it (request req_1). "
                + "Saved by the server on Nov 20 at 7:54:10 PM (request req_1).", summary().detail());
    }

    @Test
    void aServerErrorFailsTheStepItAnswers() {
        click("Cancel subscription", 0);
        click("Confirm", 5);
        answer("Confirm", 500, "req_9", 6);

        assertVerdict("failed", "failed at “Confirm”");
        assertEquals("fail", only().tone());
        assertEquals(List.of("done", "failed", "todo"), only().beats().stream().map(JourneyAttempt.Beat::state).toList());
        assertEquals("Clicked “Confirm” on Nov 20 at 7:54:05 PM: the server failed with error 500 (request req_9).", summary().detail());
    }

    @Test
    void theSaveIsFoundInAnyOrderAndWithLaterClicks() {
        saved("req_1", 6);
        answer("Confirm", 200, "req_1", 7);
        click("Confirm", 5);
        click("Close", 10);

        assertVerdict("completed", "completed");
    }

    @Test
    void aRetryThatIsSavedStillShowsTheFailure() {
        click("Confirm", 5);
        answer("Confirm", 500, "req_a", 6);
        click("Confirm", 20);
        answer("Confirm", 200, "req_b", 21);
        saved("req_b", 21);

        assertVerdict("completed", "completed, with a failure at “Confirm”");
    }

    @Test
    void aFailureAfterTheSaveIsTheHeadline() {
        click("Confirm", 5);
        answer("Confirm", 200, "req_a", 6);
        saved("req_a", 6);
        click("Confirm", 20);
        answer("Confirm", 500, "req_b", 21);

        assertVerdict("failed", "saved, then failed at “Confirm”");
    }

    @Test
    void aSecondTryThatWasNotSavedIsNotHiddenByTheFirstSave() {
        click("Confirm", 5);
        answer("Confirm", 200, "req_a", 6);
        saved("req_a", 6);
        click("Confirm", 20);
        answer("Confirm", 200, "req_b", 21);

        assertVerdict("not-saved", "saved, then “Confirm” was accepted with no save");
    }

    @Test
    void otherStepsThatWorkNeverClearAFailure() {
        click("Confirm", 5);
        answer("Confirm", 500, "req_a", 6);
        click("Send feedback", 12);
        answer("Send feedback", 200, "req_b", 13);
        click("Close", 20);

        assertVerdict("failed", "failed at “Confirm”");
    }

    @Test
    void theWorstFailureIsTheHeadline() {
        click("Confirm", 0);
        answer("Confirm", 500, "req_a", 2);
        click("Confirm", 5);
        answer("Confirm", 409, "req_b", 6);

        assertVerdict("failed", "failed at “Confirm”");
        assertEquals("fail", only().tone());
        assertTrue(summary().detail().contains("error 500 (request req_a)"), summary().detail());
    }

    @Test
    void anAnswerGoesToTheClickWithItsLabelOrToNone() {
        click("Cancel", 0);
        click("Close", 1);
        answer("Confirm", 500, "req_a", 2);

        assertVerdict("failed", "failed at “Confirm”");
        assertEquals("An answer to “Confirm”, whose click was not recorded", only().beats().get(2).says());
    }

    @Test
    void acceptedWithoutASaveIsNotBlamedOnTheCustomer() {
        click("Confirm", 0);
        answer("Confirm", 200, "req_ok", 1);
        click("Close", 3);

        assertVerdict("not-saved", "accepted, but no save was recorded");
    }

    @Test
    void acceptedAfterAFailureKeepsBoth() {
        click("Confirm", 0);
        answer("Confirm", 500, "req_a", 1);
        click("Confirm", 3);
        answer("Confirm", 200, "req_b", 4);

        assertVerdict("not-saved", "failed at “Confirm”, then accepted, but no save was recorded");
    }

    @Test
    void aSaveOfAnotherRequestNeverCompletes() {
        click("Submit survey", 0);
        answer("Submit survey", 200, "req_survey", 1);
        saved("req_agent", 20 * 60);

        assertVerdict("not-saved", "saved by the server, but not tied to a click");
    }

    @Test
    void aSaveOfAnotherRequestNeverHidesAFailure() {
        click("Confirm", 0);
        answer("Confirm", 0, null, 10);
        saved("req_1", 8);

        assertVerdict("failed", "failed at “Confirm”, and a save not tied to a click was recorded");
        assertEquals("unclear", only().tone());
        assertTrue(summary().detail().contains("Saved by the server, not tied to a click on"), summary().detail());
    }

    @Test
    void aSaveTheCustomerSawFailKeepsBothFacts() {
        click("Confirm", 0);
        saved("req_1", 1);
        answer("Confirm", 500, "req_1", 2);

        assertVerdict("completed", "completed, with a failure at “Confirm”");
    }

    @Test
    void aSaveMuchLaterStillBelongsToItsRequest() {
        click("Confirm", 0);
        answer("Confirm", 202, "req_1", 1);
        saved("req_1", 60 * 60);

        assertVerdict("completed", "completed");
    }

    @Test
    void aRenewedSessionIsNotAFailure() {
        click("Confirm", 0);
        answer("Confirm", 401, "req_1", 1);
        answer("Confirm", 200, "req_2", 2);
        saved("req_2", 2);

        assertVerdict("completed", "completed");
        assertEquals("Clicked “Confirm”", only().beats().get(1).says());
        assertEquals("the session had expired, so it was sent again", only().beats().getFirst().note());
    }

    @Test
    void aDoubleClickIsReadInTheOrderOfItsAnswers() {
        click("Confirm", 0);
        click("Confirm", 1);
        answer("Confirm", 500, "req_1", 2);
        answer("Confirm", 200, "req_2", 3);
        saved("req_2", 3);

        assertVerdict("completed", "completed, with a failure at “Confirm”");
    }

    @Test
    void aRefusalIsNotPaintedAsAFault() {
        click("Confirm", 0);
        answer("Confirm", 409, "req_no", 1);

        assertVerdict("failed", "failed at “Confirm”");
        assertEquals("unclear", only().tone());
    }

    @Test
    void quietAttemptsAreAbandonedAndRecentOnesInProgress() {
        click("Cancel subscription", 0);

        assertVerdict("abandoned", "stopped after “Cancel subscription”");
        assertTrue(summary().detail().endsWith(", then nothing more was recorded."), summary().detail());
        assertEquals("in-progress", JourneyMatcher.match(entries, START.plusSeconds(60)).getFirst().outcome());
    }

    @Test
    void halfAnHourLaterIsANewAttemptAndBothAreNamed() {
        click("Confirm", 0);
        answer("Confirm", 500, "req_a", 1);
        click("Confirm", 32 * 60);

        assertEquals(List.of("failed", "abandoned"), attempts().stream().map(JourneyAttempt::outcome).toList());
        assertTrue(summary().detail().endsWith("Cancel subscription: failed at “Confirm”."), summary().detail());
    }

    @Test
    void olderAttemptsAreCounted() {
        for (int day = 0; day < 8; day++) {
            click("Confirm", day * 86_400L);
            answer("Confirm", day == 0 ? 500 : 200, null, day * 86_400L + 1);
        }

        assertTrue(summary().detail().endsWith("2 earlier attempts are in the timeline, 1 of them failed."), summary().detail());
    }

    @Test
    void saveWithoutAnyClickIsReported() {
        saved("req_1", 0);

        assertEquals(List.of(), attempts());
        assertEquals("No clicks were recorded in this period, only server records.", summary().title());
    }

    @Test
    void gapsInsideAnAttemptAreCounted() {
        click("Cancel subscription", 0);
        entries.add(new Trail.Entry("gap", null, "gap", "system", "Recording gap", null, null, null, Map.of(), START, 2, true));

        assertEquals(2, only().missing());
    }

    /** What must hold for any trail at all, checked on random ones with a fixed seed. */
    @Test
    void noRandomTrailBreaksTheRules() {
        Random random = new Random(7);
        String[] labels = {"Confirm", "Close", null};
        int[] statuses = {0, 200, 204, 302, 401, 404, 409, 500, 503};
        for (int round = 0; round < 20_000; round++) {
            entries.clear();
            long at = 0;
            for (int i = random.nextInt(14); i >= 0; i--) {
                at += 1 + (random.nextInt(12) == 0 ? 31 * 60 : random.nextInt(60));
                String label = labels[random.nextInt(labels.length)];
                String requestId = random.nextInt(4) == 0 ? null : "req_" + random.nextInt(4);
                switch (random.nextInt(4)) {
                    case 0 -> saved(requestId, at);
                    case 1, 2 -> click(label, at);
                    default -> answer(label, statuses[random.nextInt(statuses.length)], requestId, at);
                }
            }
            String trail = entries.stream().map(e -> e.kind() + " " + e.label() + " " + e.status() + " " + e.requestId()).toList().toString();
            List<JourneyAttempt> attempts = attempts();
            for (JourneyAttempt attempt : attempts) {
                List<Trail.Entry> own = entries.stream().filter(entry -> attempt.seqs().contains(entry.seq())).toList();
                List<Integer> failed = own.stream().map(Trail.Entry::status)
                        .filter(status -> status != null && status != 401 && (status == 0 || status >= 400)).toList();
                long refused = own.stream().filter(entry -> Objects.equals(entry.status(), 401)).count();
                boolean saves = own.stream().anyMatch(entry -> "event".equals(entry.kind()));
                boolean tied = own.stream().anyMatch(event -> "event".equals(event.kind()) && event.requestId() != null
                        && own.stream().anyMatch(other -> "response".equals(other.kind()) && event.requestId().equals(other.requestId())));
                assertTrue(failed.isEmpty() || attempt.title().contains("fail"), "a failure is named: " + attempt.title() + trail);
                assertTrue(!failed.isEmpty() || refused > 0 || !attempt.title().contains("fail"), "no failure is invented: " + trail);
                assertTrue(!saves || attempt.title().contains("save") || "completed".equals(attempt.outcome()), "a save is named: " + attempt.title() + trail);
                assertTrue(!"completed".equals(attempt.outcome()) || tied, "completed needs a save of an answered request: " + trail);
                assertEquals("completed".equals(attempt.outcome()), "ok".equals(attempt.tone()), trail);
                assertTrue(!"fail".equals(attempt.tone()) || failed.stream().anyMatch(status -> status == 0 || status >= 500), trail);
                assertTrue(!attempt.title().contains("no save was recorded") || !saves, "a save is never denied: " + trail);
                long shown = attempt.beats().stream().filter(beat -> "failed".equals(beat.state())).count();
                assertTrue(shown >= failed.size() && shown <= failed.size() + refused, trail);
            }
            if (!attempts.isEmpty()) {
                assertEquals(IntStream.rangeClosed(1, entries.size()).mapToObj(Long::valueOf).toList(),
                        attempts.stream().flatMap(attempt -> attempt.seqs().stream()).sorted().toList(), "each step is in one attempt: " + trail);
            }
            Collections.shuffle(entries, random);
            assertEquals(attempts, attempts(), "the order of arrival changes nothing: " + trail);
            summary();
        }
    }
}
