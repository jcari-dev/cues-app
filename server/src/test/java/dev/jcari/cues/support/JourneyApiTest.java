package dev.jcari.cues.support;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasItem;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import dev.jcari.cues.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;

@TestPropertySource(properties = "cues.names-file=src/main/resources/demo-names.json")
class JourneyApiTest extends IntegrationTest {

    @Test
    void trailGroupsStepsIntoJourneysAndTheVerdictFollowsThem() throws Exception {
        String account = "journey-1";
        mvc.perform(post("/v1/steps").header("Origin", ORIGIN).contentType(MediaType.TEXT_PLAIN)
                .content(batch(account, "visit-journey-1",
                        view(1, "/account/plan"),
                        click(2, "cancel-subscription", "Cancel subscription"),
                        "{\"n\":3,\"id\":\"step3x\",\"t\":" + System.currentTimeMillis()
                                + ",\"kind\":\"change\",\"name\":\"cancel-subscription\",\"label\":\"Reason for jo@example.com\"}",
                        click(4, "cancel-subscription", "Submit"),
                        click(5, "cancel-subscription", "Confirm cancellation"),
                        response(6, "cancel-subscription", "Confirm cancellation", 500, "req_77"))))
                .andExpect(status().is2xxSuccessful());

        mvc.perform(get("/api/support/accounts/" + account + "/trail").with(httpBasic(REP, REP_PASSWORD)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.journeys.length()").value(1))
                .andExpect(jsonPath("$.journeys[0].name").value("Cancel subscription"))
                .andExpect(jsonPath("$.journeys[0].outcome").value("failed"))
                .andExpect(jsonPath("$.journeys[0].beats[3].requestId").value("req_77"))
                .andExpect(jsonPath("$.journeys[0].beats[3].state").value("failed"))
                .andExpect(jsonPath("$.journeys[0].beats[4].state").value("todo"))
                .andExpect(jsonPath("$.journeys[0].seqs.length()").value(5))
                .andExpect(jsonPath("$.entries[?(@.kind == 'view')].label").value(hasItem("Subscription settings")))
                .andExpect(jsonPath("$.entries[?(@.kind == 'change')].label").value(hasItem("Reason for [email]")))
                .andExpect(jsonPath("$.summary.tone").value("fail"))
                .andExpect(jsonPath("$.summary.title").value("Cancel subscription: failed at “Confirm cancellation”."));

        mvc.perform(get("/api/support/accounts/" + account + "/record").with(httpBasic(REP, REP_PASSWORD)))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Disposition", containsString("record-journey-1.txt")))
                .andExpect(content().string(containsString("Cancel subscription: failed at “Confirm cancellation”.")))
                .andExpect(content().string(containsString("Intact. ")))
                .andExpect(content().string(containsString("| Customer's browser | Opened Subscription settings (/account/plan)")))
                .andExpect(content().string(containsString("| Customer's browser | Changed the field \"Reason for [email]\" (cancel-subscription), value not recorded")))
                .andExpect(content().string(containsString("| Customer's browser | Clicked \"Submit\" (cancel-subscription)")))
                .andExpect(content().string(containsString("| Customer's browser | Server failed with error 500 to \"Confirm cancellation\" (cancel-subscription), request req_77")));
    }

    @Test
    void stepsDeliveredLateKeepTheirOrder() throws Exception {
        long now = System.currentTimeMillis();
        String step = "{\"n\":%d,\"id\":\"late%dx\",\"t\":%d,\"kind\":\"%s\",\"name\":\"pay\",\"label\":\"Pay\"%s}";
        mvc.perform(post("/v1/steps").header("Origin", ORIGIN).contentType(MediaType.TEXT_PLAIN)
                .content(batch("journey-3", "visit-journey-3",
                        step.formatted(1, 1, now - 310_000, "click", ""),
                        step.formatted(2, 2, now - 309_000, "response", ",\"status\":200"),
                        step.formatted(3, 3, now - 280_000, "click", ""),
                        step.formatted(4, 4, now - 279_000, "response", ",\"status\":500"))))
                .andExpect(status().is2xxSuccessful());

        mvc.perform(get("/api/support/accounts/journey-3/trail").with(httpBasic(REP, REP_PASSWORD)))
                .andExpect(jsonPath("$.summary.title").value("Pay: failed at “Pay”."));
    }

    @Test
    void serverEventsReadInPlainWords() throws Exception {
        String account = "journey-2";
        mvc.perform(post("/v1/steps").header("Origin", ORIGIN).contentType(MediaType.TEXT_PLAIN)
                .content(batch(account, "visit-journey-2",
                        click(1, "cancel-subscription", "Cancel subscription"),
                        click(2, "cancel-subscription", "Submit"))))
                .andExpect(status().is2xxSuccessful());
        mvc.perform(post("/v1/server-events").header("Authorization", "Bearer " + SERVER_KEY).contentType(MediaType.APPLICATION_JSON)
                .content("{\"id\":\"event-journey-2\",\"account\":\"journey-2\",\"name\":\"renewal-charged\"}"))
                .andExpect(status().isOk());

        mvc.perform(get("/api/support/accounts/" + account + "/trail").with(httpBasic(REP, REP_PASSWORD)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.entries[?(@.kind == 'event')].label").value(hasItem("Charged the monthly renewal")));
    }

}
