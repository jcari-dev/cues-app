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

    private static final String TAG = "cancel-subscription";
    private static final Instant START = Instant.parse("2026-11-20T19:54:00Z");

    private final List<Trail.Entry> entries = new ArrayList<>();
    private long seq;

    private String visit = "visit1";

    private void step(String kind, String source, String name, String label, Integer status, String requestId, long atSeconds) {
        seq++;
        entries.add(new Trail.Entry("step", seq, kind, source, name, label, status, requestId, Map.of(),
                START.plusSeconds(atSeconds), START.plusSeconds(atSeconds), visit, (int) seq, null, false, false));
    }

    private void click(String label, long at) {
        step("click", "browser", TAG, label, null, null, at);
    }

    private void answer(String label, int status, String requestId, long at) {
        step("response", "browser", TAG, label, status, requestId, at);
    }

    private void response(int status, String requestId, long at) {
        step("response", "browser", TAG, null, status, requestId, at);
    }

    private void saved(String requestId, long at) {
        step("event", "server", TAG, null, null, requestId, at);
    }

    private List<JourneyAttempt> match(long nowSeconds) {
        return JourneyMatcher.match(entries, START.plusSeconds(nowSeconds));
    }

    private List<String> outcomes() {
        return match(120 * 60).stream().map(JourneyAttempt::outcome).toList();
    }

    private Summary summary() {
        return Summary.of("4812", List.of(), List.of(), new ChainCheck(true, 0, null, null), ZoneId.of("UTC"), match(120 * 60));
    }

    private void startAndConfirm(long at) {
        click("Cancel subscription", at);
        click("Confirm", at + 5);
    }

    @Test
    void everythingUnderOneNameIsOneAttemptAndTheServersEventCompletesIt() {
        step("view", "browser", "/account/plan", null, null, null, 0);
        click("Cancel subscription", 2);
        step("change", "browser", TAG, "Why are you leaving?", null, null, 5);
        click("Confirm", 9);
        saved("req_1", 10);
        response(200, "req_1", 10);

        JourneyAttempt attempt = match(60).getFirst();

        assertEquals("Cancel subscription", attempt.name());
        assertEquals("completed", attempt.outcome());
        assertEquals(List.of("Clicked “Cancel subscription”", "Changed “Why are you leaving?”", "Clicked “Confirm”", "Saved by the server"),
                attempt.beats().stream().map(JourneyAttempt.Beat::says).toList());
        assertEquals(List.of("done", "done", "done", "done"), attempt.beats().stream().map(JourneyAttempt.Beat::state).toList());
        assertEquals(List.of(2L, 3L, 4L, 5L, 6L), attempt.seqs());
    }

    @Test
    void aServerErrorFailsTheStepItAnswers() {
        startAndConfirm(0);
        response(500, "req_9", 6);

        JourneyAttempt attempt = match(60).getFirst();

        assertEquals("failed", attempt.outcome());
        assertEquals("“Confirm”", attempt.last());
        assertEquals("req_9", attempt.failure().requestId());
        assertEquals(List.of("done", "failed", "todo"), attempt.beats().stream().map(JourneyAttempt.Beat::state).toList());
        assertNull(attempt.beats().getLast().at());
    }

    @Test
    void clickingAgainCountsAsAnotherTry() {
        click("Confirm", 5);
        response(0, null, 15);
        click("Confirm", 20);
        response(0, null, 30);

        assertEquals(1, match(60).size());
        assertEquals(2, match(60).getFirst().tries());
        assertEquals("the request never reached the server", match(60).getFirst().failure().reason());
    }

    @Test
    void aRetryThatIsSavedCompletesTheAttempt() {
        startAndConfirm(0);
        response(500, "req_a", 6);
        click("Confirm", 20);
        response(200, "req_b", 21);
        saved("req_b", 21);

        assertEquals(List.of("completed"), outcomes());
        assertNull(match(60).getFirst().failure());
    }

    @Test
    void laterClicksAndOtherAnswersDoNotHideAFailure() {
        startAndConfirm(0);
        response(500, "req_a", 6);
        click("Close", 10);
        click("Send feedback", 12);
        response(200, "req_b", 13);

        assertEquals(List.of("failed"), outcomes());
        assertEquals("“Confirm”", match(60).getFirst().last());
    }

    @Test
    void closingAfterTheSaveStaysCompleted() {
        startAndConfirm(0);
        response(200, "req_a", 6);
        saved("req_a", 6);
        click("Close", 10);

        assertEquals(List.of("completed"), outcomes());
    }

    @Test
    void aNewTryAfterTheSaveIsItsOwnAttempt() {
        startAndConfirm(0);
        response(200, "req_a", 6);
        saved("req_a", 6);
        click("Confirm", 10);
        response(500, "req_b", 11);

        assertEquals(List.of("completed", "failed"), outcomes());
        assertTrue(summary().detail().contains("An earlier attempt was saved by the server"), summary().detail());
    }

    @Test
    void aClickOnThePageAfterTheSaveStaysCompleted() {
        startAndConfirm(0);
        response(200, "req_a", 6);
        saved("req_a", 6);
        visit = "visit2";
        click("Done", 60);

        assertEquals(List.of("completed"), outcomes());
        assertTrue(summary().detail().endsWith("After that: Clicked “Done”."), summary().detail());
    }

    @Test
    void theVerdictFollowsTheJourneyUsedLast() {
        click("Cancel subscription", 0);
        step("click", "browser", "apply-coupon", "Apply", null, null, 10);
        click("Confirm", 20);
        response(500, "req_a", 21);

        assertEquals("Cancel subscription: failed at “Confirm”.", summary().title());
    }

    @Test
    void anAnswerBelongsToTheClickItCarriesTheLabelOf() {
        click("Confirm", 0);
        click("Close", 1);
        answer("Confirm", 500, "req_a", 2);
        answer("Close", 200, "req_b", 3);
        click("Send feedback", 5);
        answer("Send feedback", 404, "req_c", 6);

        assertEquals("Cancel subscription: failed at “Confirm”.", summary().title());
    }

    @Test
    void aClickAfterAnAcceptedRequestDoesNotHideIt() {
        startAndConfirm(0);
        response(200, "req_a", 6);
        click("Close", 8);

        assertTrue(summary().detail().contains("the server accepted “Confirm”"), summary().detail());
    }

    @Test
    void aSaveUnderAnotherRequestDoesNotCompleteAnAcceptedStep() {
        click("Submit survey", 0);
        response(200, "req_survey", 1);
        saved("req_agent", 20 * 60);

        assertEquals(List.of("not-saved"), outcomes());
    }

    @Test
    void aSaveDoesNotReachBackToAnOlderAttempt() {
        startAndConfirm(0);
        response(500, "req_a", 6);
        saved("req_b", 60 * 60);
        answer("Confirm", 200, "req_b", 60 * 60);

        assertEquals(List.of("failed"), outcomes());
    }

    @Test
    void quietAttemptsAreAbandonedAndRecentOnesInProgress() {
        click("Cancel subscription", 0);

        assertEquals("in-progress", match(60).getFirst().outcome());
        assertEquals("abandoned", match(31 * 60).getFirst().outcome());
        assertEquals("Cancel subscription: stopped after “Cancel subscription”.", summary().title());
        assertTrue(summary().detail().endsWith(", then nothing more. No save was recorded."), summary().detail());
    }

    @Test
    void halfAnHourLaterIsANewAttempt() {
        click("Cancel subscription", 0);
        click("Cancel subscription", 31 * 60);

        assertEquals(List.of("abandoned", "abandoned"), outcomes());
    }

    @Test
    void anAcceptedRequestThatWasNeverSavedIsNotBlamedOnTheCustomer() {
        startAndConfirm(0);
        response(200, "req_ok", 6);

        assertEquals(List.of("not-saved"), outcomes());
        assertEquals("Cancel subscription: accepted, but no save was recorded.", summary().title());
    }

    @Test
    void aRefusalIsNotPaintedAsAFault() {
        startAndConfirm(0);
        response(409, "req_no", 6);

        assertEquals("the server refused it with error 409", match(60).getFirst().failure().reason());
        assertEquals("unclear", summary().tone());
    }

    @Test
    void aSaveThatArrivesBeforeTheBrowsersStepsStillCompletes() {
        saved("req_1", 10);
        startAndConfirm(4);
        response(200, "req_1", 10);

        assertEquals(List.of("completed"), outcomes());
    }

    @Test
    void aSaveGoesToTheAttemptWithItsRequestId() {
        startAndConfirm(0);
        response(200, "req_a", 6);
        saved("req_b", 40 * 60 + 6);
        startAndConfirm(40 * 60);
        response(200, "req_b", 40 * 60 + 6);

        assertEquals(List.of("not-saved", "completed"), outcomes());
    }

    @Test
    void aSaveWhoseAnswerNeverReachedTheBrowserCompletesAndKeepsTheFailure() {
        saved("req_1", 10);
        startAndConfirm(4);
        response(0, null, 20);

        assertEquals(List.of("completed"), outcomes());
        assertEquals("ok", summary().tone());
        assertTrue(summary().detail().endsWith("The browser also reported that the request never reached the server."), summary().detail());
    }

    @Test
    void aSaveBySomeoneElseNeverHidesAFailure() {
        startAndConfirm(0);
        response(409, "req_1", 6);
        saved("req_agent", 30);

        assertEquals(List.of("failed"), outcomes());
        assertTrue(summary().detail().contains("could not be tied to this attempt"), summary().detail());
    }

    @Test
    void aSaveThatTheCustomerSawFailKeepsBothFacts() {
        startAndConfirm(0);
        saved("req_1", 6);
        response(500, "req_1", 6);

        assertEquals("completed", match(60).getFirst().outcome());
        assertEquals(500, match(60).getFirst().failure().status());
    }

    @Test
    void aSaveLongBeforeOrAfterAnAttemptDoesNotCompleteIt() {
        saved("req_old", 0);
        startAndConfirm(100);
        saved("req_later", 105 + 31 * 60);

        assertEquals(List.of("abandoned"), outcomes());
    }

    @Test
    void gapsInsideAnAttemptAreCounted() {
        click("Cancel subscription", 0);
        entries.add(new Trail.Entry("gap", null, "gap", "system", "Recording gap", null, null, null, Map.of(),
                START.plusSeconds(1), null, "visit1", 1, 2, true, false));

        assertEquals(2, match(31 * 60).getFirst().missing());
    }
}
