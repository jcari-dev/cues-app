package dev.jcari.cues.setup;

import static org.hamcrest.Matchers.contains;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import dev.jcari.cues.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;

class SetupApiTest extends IntegrationTest {

    private ResultActions signs() throws Exception {
        return mvc.perform(get("/api/support/setup").with(httpBasic(REP, REP_PASSWORD))).andExpect(status().isOk());
    }

    private void send(String origin, String body) throws Exception {
        mvc.perform(post("/v1/steps").header("Origin", origin).contentType(MediaType.TEXT_PLAIN).content(body));
    }

    @Test
    void needsASignedInRep() throws Exception {
        mvc.perform(get("/api/support/setup")).andExpect(status().isUnauthorized());
    }

    @Test
    void theScriptRequestShowsWhichSiteLoadedItAndWhetherItIsAllowed() throws Exception {
        mvc.perform(get("/cues.js").header("Referer", ORIGIN + "/account/plan?secret=1")).andExpect(status().isOk());
        signs().andExpect(jsonPath("$.script.origin").value(ORIGIN))
                .andExpect(jsonPath("$.script.allowed").value(true))
                .andExpect(jsonPath("$.allowedOrigins").value(contains(ORIGIN)));

        mvc.perform(get("/cues.js").header("Referer", "https://www.myapp.test/"));
        signs().andExpect(jsonPath("$.script.origin").value("https://www.myapp.test"))
                .andExpect(jsonPath("$.script.allowed").value(false));

        mvc.perform(get("/cues.js").header("Referer", "javascript:alert(1)"));
        signs().andExpect(jsonPath("$.script.origin").value("https://www.myapp.test"));
    }

    @Test
    void aWorkingFlowShowsItsAccountClickAnswerAndSave() throws Exception {
        send(ORIGIN, batch("setup-1", "visit-setup-1", view(1, "/account/plan"),
                click(2, "cancel-subscription", "Cancel subscription"),
                response(3, "cancel-subscription", "Cancel subscription", 200, "req_setup")));
        mvc.perform(post("/v1/server-events").header("Authorization", "Bearer " + SERVER_KEY).contentType(MediaType.APPLICATION_JSON)
                .content("{\"id\":\"setup-save-1\",\"account\":\"setup-1\",\"name\":\"cancel-subscription\",\"requestId\":\"req_setup\"}"));

        signs().andExpect(jsonPath("$.page.account").value("setup-1"))
                .andExpect(jsonPath("$.click.label").value("Cancel subscription"))
                .andExpect(jsonPath("$.answer.status").value(200))
                .andExpect(jsonPath("$.answer.requestId").value("req_setup"))
                .andExpect(jsonPath("$.save.requestId").value("req_setup"));
    }

    @Test
    void aRefusedBatchSaysWhy() throws Exception {
        send(ORIGIN, batch("setup-2", "visit-setup-2", view(1, "/")).replace("\"token\":\"v1.", "\"token\":\"v1.x"));
        signs().andExpect(jsonPath("$.refusal.reason").value("The token was not signed with this server's CUES_SIGNING_SECRET."));
    }
}
