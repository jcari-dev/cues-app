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

@TestPropertySource(properties = "cues.journeys-file=src/main/resources/demo-journeys.json")
class JourneyApiTest extends IntegrationTest {

    @Test
    void trailGroupsStepsIntoJourneysAndTheVerdictFollowsThem() throws Exception {
        String account = "journey-1";
        mvc.perform(post("/v1/steps").header("Origin", ORIGIN).contentType(MediaType.TEXT_PLAIN)
                .content(batch(account, "visit-journey-1",
                        view(1, "/account/plan"),
                        click(2, "cancel-subscription", "Cancel subscription"),
                        "{\"n\":3,\"id\":\"step3x\",\"t\":" + System.currentTimeMillis()
                                + ",\"kind\":\"change\",\"name\":\"cancel-reason\",\"label\":\"Reason for jo@example.com\"}",
                        click(4, "cancel-survey", "Submit"),
                        click(5, "cancel-confirm", "Confirm cancellation"),
                        response(6, "cancel-confirm", 500, "req_77"))))
                .andExpect(status().is2xxSuccessful());

        mvc.perform(get("/api/support/accounts/" + account + "/trail").with(httpBasic(REP, REP_PASSWORD)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.journeys.length()").value(1))
                .andExpect(jsonPath("$.journeys[0].name").value("Cancel subscription"))
                .andExpect(jsonPath("$.journeys[0].outcome").value("failed"))
                .andExpect(jsonPath("$.journeys[0].reached").value(3))
                .andExpect(jsonPath("$.journeys[0].failure.requestId").value("req_77"))
                .andExpect(jsonPath("$.journeys[0].beats[2].state").value("failed"))
                .andExpect(jsonPath("$.journeys[0].beats[3].state").value("todo"))
                .andExpect(jsonPath("$.journeys[0].seqs.length()").value(5))
                .andExpect(jsonPath("$.entries[?(@.kind == 'view')].label").value(hasItem("Subscription settings")))
                .andExpect(jsonPath("$.entries[?(@.kind == 'change')].label").value(hasItem("Reason for [email]")))
                .andExpect(jsonPath("$.summary.tone").value("fail"))
                .andExpect(jsonPath("$.summary.title").value("Cancel subscription: failed at step 3 of 4."));

        mvc.perform(get("/api/support/accounts/" + account + "/record").with(httpBasic(REP, REP_PASSWORD)))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Disposition", containsString("record-journey-1.txt")))
                .andExpect(content().string(containsString("Cancel subscription: failed at step 3 of 4.")))
                .andExpect(content().string(containsString("The customer's browser reported a failure: the server failed with error 500.")))
                .andExpect(content().string(containsString("Intact. ")))
                .andExpect(content().string(containsString("| Customer's browser | Opened Subscription settings (/account/plan)")))
                .andExpect(content().string(containsString("| Customer's browser | Changed the field \"Reason for [email]\" (cancel-reason), value not recorded")))
                .andExpect(content().string(containsString("| Customer's browser | Clicked \"Submit\" (cancel-survey)")))
                .andExpect(content().string(containsString("| Customer's browser | Server failed with error 500 to cancel-confirm, request req_77")));
    }

    @Test
    void serverEventsReadInPlainWords() throws Exception {
        String account = "journey-2";
        mvc.perform(post("/v1/steps").header("Origin", ORIGIN).contentType(MediaType.TEXT_PLAIN)
                .content(batch(account, "visit-journey-2",
                        click(1, "cancel-subscription", "Cancel subscription"),
                        click(2, "cancel-survey", "Submit"))))
                .andExpect(status().is2xxSuccessful());
        mvc.perform(post("/v1/server-events").header("Authorization", "Bearer " + SERVER_KEY).contentType(MediaType.APPLICATION_JSON)
                .content("{\"id\":\"event-journey-2\",\"account\":\"journey-2\",\"name\":\"renewal-charged\"}"))
                .andExpect(status().isOk());

        mvc.perform(get("/api/support/accounts/" + account + "/trail").with(httpBasic(REP, REP_PASSWORD)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.entries[?(@.kind == 'event')].label").value(hasItem("Charged the monthly renewal")));
    }

}
