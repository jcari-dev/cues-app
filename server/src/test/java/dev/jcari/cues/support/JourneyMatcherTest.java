package dev.jcari.cues.support;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.jcari.cues.ledger.ChainCheck;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class JourneyMatcherTest {

    private static final Journey CANCEL = new Journey("cancel", "Cancel subscription", List.of(
            new Journey.Step("cancel-subscription", null, "Started cancelling"),
            new Journey.Step("cancel-confirm", null, "Confirmed the cancellation"),
            new Journey.Step(null, "cancellation-saved", "Cancellation saved")));
    private static final Journey CARD = new Journey("card", "Update payment card", List.of(
            new Journey.Step("card-edit", null, "Opened the card form"),
            new Journey.Step("card-save", null, "Saved the new card"),
            new Journey.Step(null, "card-updated", "Card updated")));
    private static final Instant START = Instant.parse("2026-11-20T19:54:00Z");

    private final List<Trail.Entry> entries = new ArrayList<>();
    private long seq;

    private void step(String kind, String source, String name, Integer status, String requestId, long atSeconds) {
        seq++;
        entries.add(new Trail.Entry("step", seq, kind, source, name, null, status, requestId, Map.of(),
                START.plusSeconds(atSeconds), START.plusSeconds(atSeconds), "visit1", (int) seq, null, false, false));
    }

    private void click(String tag, long at) {
        step("click", "browser", tag, null, null, at);
    }

    private void response(String tag, int status, String requestId, long at) {
        step("response", "browser", tag, status, requestId, at);
    }

    private void event(String name, String requestId, long at) {
        step("event", "server", name, null, requestId, at);
    }

    private List<JourneyAttempt> match(long nowSeconds) {
        return JourneyMatcher.match(entries, List.of(CANCEL, CARD), START.plusSeconds(nowSeconds));
    }

    @Test
    void allStepsInOrderComplete() {
        step("view", "browser", "/account/plan", null, null, 0);
        click("cancel-subscription", 2);
        click("cancel-confirm", 9);
        event("cancellation-saved", "req_1", 10);
        response("cancel-confirm", 200, "req_1", 10);

        List<JourneyAttempt> attempts = match(60);

        assertEquals(1, attempts.size());
        JourneyAttempt attempt = attempts.getFirst();
        assertEquals("completed", attempt.outcome());
        assertEquals(3, attempt.reached());
        assertEquals("req_1", attempt.requestId());
        assertEquals(List.of("done", "done", "done"), attempt.beats().stream().map(JourneyAttempt.Beat::state).toList());
        assertEquals(List.of(2L, 3L, 4L, 5L), attempt.seqs());
    }

    @Test
    void serverErrorFailsTheStepItAnswers() {
        click("cancel-subscription", 0);
        click("cancel-confirm", 5);
        response("cancel-confirm", 500, "req_9", 6);

        JourneyAttempt attempt = match(60).getFirst();

        assertEquals("failed", attempt.outcome());
        assertEquals(2, attempt.reached());
        assertEquals(500, attempt.failure().status());
        assertEquals("req_9", attempt.failure().requestId());
        assertEquals(List.of("done", "failed", "todo"), attempt.beats().stream().map(JourneyAttempt.Beat::state).toList());
        assertNull(attempt.beats().get(2).at());
    }

    @Test
    void clickingTheFailedStepAgainIsAnotherTryOfTheSameAttempt() {
        click("card-edit", 0);
        click("card-save", 5);
        response("card-save", 0, null, 15);
        click("card-save", 20);
        response("card-save", 0, null, 30);

        List<JourneyAttempt> attempts = match(60);

        assertEquals(1, attempts.size());
        assertEquals("failed", attempts.getFirst().outcome());
        assertEquals(2, attempts.getFirst().tries());
        assertEquals("the request never reached the server", attempts.getFirst().failure().reason());
    }

    @Test
    void startingOverMakesANewAttempt() {
        click("cancel-subscription", 0);
        click("cancel-confirm", 5);
        response("cancel-confirm", 500, "req_a", 6);
        click("cancel-subscription", 120);
        click("cancel-confirm", 125);
        event("cancellation-saved", "req_b", 126);

        List<JourneyAttempt> attempts = match(200);

        assertEquals(List.of("failed", "completed"), attempts.stream().map(JourneyAttempt::outcome).toList());
    }

    @Test
    void quietAttemptsAreAbandonedAndRecentOnesInProgress() {
        click("cancel-subscription", 0);

        assertEquals("in-progress", match(60).getFirst().outcome());
        assertEquals("abandoned", match(31 * 60).getFirst().outcome());
        Summary summary = Summary.of("4812", List.of(), List.of(), new ChainCheck(true, 0, null, null), ZoneId.of("UTC"), match(31 * 60));
        assertEquals("Cancel subscription: stopped after step 1 of 3.", summary.title());
        assertTrue(summary.detail().endsWith(", then nothing more. “Confirmed the cancellation” never happened."), summary.detail());
    }

    @Test
    void anAcceptedRequestWhoseResultWasNeverRecordedIsNotBlamedOnTheCustomer() {
        click("cancel-subscription", 0);
        click("cancel-confirm", 5);
        response("cancel-confirm", 200, "req_ok", 6);

        JourneyAttempt attempt = match(31 * 60).getFirst();

        assertEquals("not-saved", attempt.outcome());
        Summary summary = Summary.of("4812", List.of(), List.of(), new ChainCheck(true, 0, null, null), ZoneId.of("UTC"), List.of(attempt));
        assertEquals("Cancel subscription: accepted, but never saved.", summary.title());
    }

    @Test
    void aRefusedRequestFailsTheStep() {
        click("cancel-subscription", 0);
        click("cancel-confirm", 5);
        response("cancel-confirm", 409, "req_no", 6);

        JourneyAttempt attempt = match(60).getFirst();

        assertEquals("failed", attempt.outcome());
        assertEquals("the server refused it with error 409", attempt.failure().reason());
        assertEquals("unclear", Summary.of("4812", List.of(), List.of(), new ChainCheck(true, 0, null, null), ZoneId.of("UTC"), List.of(attempt)).tone());
    }

    @Test
    void aServerEventThatArrivesBeforeTheBrowsersStepsStillCompletes() {
        event("cancellation-saved", "req_1", 10);
        click("cancel-subscription", 2);
        click("cancel-confirm", 9);
        response("cancel-confirm", 200, "req_1", 10);

        assertEquals("completed", match(31 * 60).getFirst().outcome());
    }

    @Test
    void aServerEventCompletesTheAttemptWithItsRequestId() {
        click("cancel-subscription", 0);
        click("cancel-confirm", 5);
        response("cancel-confirm", 200, "req_a", 6);
        event("cancellation-saved", "req_b", 66);
        click("cancel-subscription", 60);
        click("cancel-confirm", 65);
        response("cancel-confirm", 200, "req_b", 66);

        assertEquals(List.of("not-saved", "completed"), match(31 * 60).stream().map(JourneyAttempt::outcome).toList());
    }

    @Test
    void aSaveWhoseAnswerNeverReachedTheBrowserCompletesAndKeepsTheFailure() {
        event("cancellation-saved", "req_1", 10);
        click("cancel-subscription", 2);
        click("cancel-confirm", 9);
        response("cancel-confirm", 0, null, 20);

        List<JourneyAttempt> attempts = match(60);

        assertEquals("completed", attempts.getFirst().outcome());
        Summary summary = Summary.of("4812", List.of(), List.of(), new ChainCheck(true, 0, null, null), ZoneId.of("UTC"), attempts);
        assertEquals("ok", summary.tone());
        assertTrue(summary.detail().endsWith("The browser also reported that the request never reached the server."), summary.detail());
    }

    @Test
    void aSaveBySomeoneElseNeverHidesAFailedAttempt() {
        click("cancel-subscription", 0);
        event("cancellation-saved", "req_agent", 3);
        click("cancel-confirm", 5);
        response("cancel-confirm", 409, "req_1", 6);
        event("cancellation-saved", "req_agent2", 30);

        assertEquals("failed", match(60).getFirst().outcome());
    }

    @Test
    void aSaveThatTheCustomerSawFailKeepsBothFacts() {
        click("cancel-subscription", 0);
        click("cancel-confirm", 5);
        event("cancellation-saved", "req_1", 6);
        response("cancel-confirm", 500, "req_1", 6);

        JourneyAttempt attempt = match(60).getFirst();

        assertEquals("completed", attempt.outcome());
        assertEquals(500, attempt.failure().status());
    }

    @Test
    void aSaveLongBeforeOrAfterAnAttemptDoesNotCompleteIt() {
        event("cancellation-saved", "req_old", 0);
        click("cancel-subscription", 100);
        click("cancel-confirm", 105);
        response("cancel-confirm", 500, "req_new", 106);
        event("cancellation-saved", "req_later", 106 + 31 * 60);

        assertEquals("failed", match(120 * 60).getFirst().outcome());
    }

    @Test
    void gapsInsideAnAttemptAreCounted() {
        click("cancel-subscription", 0);
        entries.add(new Trail.Entry("gap", null, "gap", "system", "Recording gap", null, null, null, Map.of(),
                START.plusSeconds(1), null, "visit1", 1, 2, true, false));

        JourneyAttempt attempt = match(31 * 60).getFirst();

        assertEquals("abandoned", attempt.outcome());
        assertEquals(2, attempt.missing());
    }

}
