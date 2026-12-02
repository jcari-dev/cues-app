package dev.jcari.cues.ingest;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import dev.jcari.cues.IntegrationTest;
import dev.jcari.cues.client.CuesToken;
import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

class IngestApiTest extends IntegrationTest {

    @Autowired
    private RateLimiter limiter;

    private static MockHttpServletRequestBuilder steps(String body) {
        return post("/v1/steps").header("Origin", ORIGIN).contentType(MediaType.TEXT_PLAIN).content(body);
    }

    @Test
    void acceptsABatchFromAnAllowedSite() throws Exception {
        mvc.perform(steps(batch("ingest-1", "visit-ingest-1", view(1, "/account/plan"),
                        click(2, "cancel-confirm", "Confirm cancellation"))))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", ORIGIN))
                .andExpect(jsonPath("$.accepted").value(2));
    }

    @Test
    void servesTheScriptToAllowedSitesForIntegrityChecks() throws Exception {
        mvc.perform(get("/cues.js").header("Origin", ORIGIN))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", ORIGIN));
    }

    @Test
    void withoutDemoModeTheDemoIsClosedAndOwnOriginIsNotAllowed() throws Exception {
        mvc.perform(get("/demo/api/session")).andExpect(status().isUnauthorized());
        mvc.perform(get("/demo/")).andExpect(status().isUnauthorized());
        mvc.perform(post("/v1/steps").header("Origin", "http://localhost").contentType(MediaType.TEXT_PLAIN)
                        .content(batch("ingest-7", "visit-ingest-7", view(1, "/"))))
                .andExpect(status().isForbidden());
    }

    @Test
    void sameBatchTwiceIsStoredOnce() throws Exception {
        String body = batch("ingest-2", "visit-ingest-2", view(1, "/account/plan"));

        mvc.perform(steps(body)).andExpect(jsonPath("$.accepted").value(1));
        mvc.perform(steps(body)).andExpect(jsonPath("$.accepted").value(0));
    }

    @Test
    void refusesOtherSites() throws Exception {
        mvc.perform(post("/v1/steps").header("Origin", "https://evil.test").contentType(MediaType.TEXT_PLAIN)
                        .content(batch("ingest-3", "visit-ingest-3", view(1, "/"))))
                .andExpect(status().isForbidden());
    }

    @Test
    void refusesRequestsWithoutAnOrigin() throws Exception {
        mvc.perform(post("/v1/steps").contentType(MediaType.TEXT_PLAIN)
                        .content(batch("ingest-4", "visit-ingest-4", view(1, "/"))))
                .andExpect(status().isForbidden());
    }

    @Test
    void refusesExpiredAndForeignTokens() throws Exception {
        String expired = new CuesToken(SIGNING_SECRET).sign("ingest-5", Instant.now().minusSeconds(1));
        mvc.perform(steps("{\"token\":\"" + expired + "\",\"visit\":\"visit-ingest-5\",\"steps\":[" + view(1, "/") + "]}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error").value("The token expired. Have your backend put a fresh one on the page."));

        String foreign = new CuesToken("another-secret-another-secret-123").sign("ingest-5", Instant.now().plusSeconds(60));
        mvc.perform(steps("{\"token\":\"" + foreign + "\",\"visit\":\"visit-ingest-5\",\"steps\":[" + view(1, "/") + "]}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void refusesOversizedAndInvalidBatches() throws Exception {
        String[] many = new String[IngestService.MAX_STEPS + 1];
        for (int i = 0; i < many.length; i++) {
            many[i] = view(i + 1, "/");
        }
        mvc.perform(steps(batch("ingest-6", "visit-ingest-6", many))).andExpect(status().isPayloadTooLarge());
        mvc.perform(steps(batch("ingest-6", "visit-ingest-6", click(1, "Not A Tag", "x")))).andExpect(status().isBadRequest());
        mvc.perform(steps("x".repeat(64 * 1024 + 1))).andExpect(status().isPayloadTooLarge());
        mvc.perform(steps("{}").header("Transfer-Encoding", "chunked")).andExpect(status().isLengthRequired());
        mvc.perform(steps("not json")).andExpect(status().isBadRequest());
    }

    @Test
    void aBackdatedClickGetsTheServersTime() throws Exception {
        long yesterday = Instant.now().minusSeconds(20 * 3600).toEpochMilli();
        mvc.perform(steps(batch("ingest-8", "visit-ingest-8", "{\"n\":1,\"id\":\"backdated1\",\"t\":" + yesterday
                + ",\"kind\":\"click\",\"name\":\"cancel-confirm\"}"))).andExpect(status().isOk());

        assertEquals(0, jdbc.sql("select count(*) from steps where account = 'ingest-8' and client_time is not null")
                .query(Integer.class).single());
    }

    @Test
    void oneAccountCannotFillTheLedger() throws Exception {
        for (int i = 0; i < RateLimiter.STEPS_PER_DAY / 50; i++) {
            assertTrue(limiter.tryAcquireSteps("ingest-9", 50));
        }
        mvc.perform(steps(batch("ingest-9", "visit-ingest-9", view(1, "/")))).andExpect(status().isTooManyRequests());
    }

    @Test
    void longLabelsAreCleanedQuickly() {
        assertTimeoutPreemptively(Duration.ofSeconds(1), () -> Sanitizer.label("a".repeat(64_000)));
    }

    @Test
    void serverEventsNeedTheServerKey() throws Exception {
        String event = "{\"id\":\"event-ingest-7\",\"account\":\"ingest-7\",\"name\":\"renewal-skipped\","
                + "\"data\":{\"reason\":\"subscription cancelled\"}}";

        mvc.perform(post("/v1/server-events").contentType(MediaType.APPLICATION_JSON).content(event))
                .andExpect(status().isUnauthorized());
        mvc.perform(post("/v1/server-events").header("Authorization", "Bearer " + SERVER_KEY)
                        .contentType(MediaType.APPLICATION_JSON).content(event))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accepted").value(1));
    }
}
