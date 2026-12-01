package dev.jcari.cues.demo;

import static org.hamcrest.Matchers.startsWith;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import dev.jcari.cues.IntegrationTest;
import dev.jcari.cues.client.CuesToken;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;

@TestPropertySource(properties = "cues.demo=true")
class DemoApiTest extends IntegrationTest {

    @Autowired
    private ObjectMapper json;

    private long serverEvents(String account) {
        return jdbc.sql("select count(*) from steps where account = :account and source = 'server'")
                .param("account", account).query(Long.class).single();
    }

    @Test
    void signsATokenForADemoAccountAndKeepsAGivenOne() throws Exception {
        String body = mvc.perform(get("/demo/api/session"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        JsonNode session = json.readTree(body);
        String account = session.get("account").asText();

        assertTrue(DemoController.DEMO_ACCOUNT.matcher(account).matches());
        assertEquals(account, new CuesToken(SIGNING_SECRET).verify(session.get("token").asText(), Instant.now()).account());

        mvc.perform(get("/demo/api/session").param("account", "demo-live-0042"))
                .andExpect(jsonPath("$.account").value("demo-live-0042"));
        mvc.perform(get("/demo/api/session").param("account", "someone-else"))
                .andExpect(jsonPath("$.account").value(startsWith("demo-live-")));
    }

    @Test
    void recordsAServerEventOnlyWhenTheCancellationIsSaved() throws Exception {
        String account = "demo-live-0101";

        mvc.perform(post("/demo/api/cancel").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"account\":\"" + account + "\",\"fail\":true}"))
                .andExpect(status().isInternalServerError())
                .andExpect(header().exists("x-request-id"));
        assertEquals(0, serverEvents(account));

        mvc.perform(post("/demo/api/cancel").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"account\":\"" + account + "\",\"fail\":false}"))
                .andExpect(status().isOk())
                .andExpect(header().exists("x-request-id"));
        assertEquals(1, serverEvents(account));
    }

    @Test
    void refusesAccountsOutsideTheDemoRange() throws Exception {
        mvc.perform(post("/demo/api/cancel").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"account\":\"4812\",\"fail\":false}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void theDemoPageMaySendStepsFromThisServersOwnOrigin() throws Exception {
        mvc.perform(post("/v1/steps").header("Origin", "http://localhost").contentType(MediaType.TEXT_PLAIN)
                        .content(batch("demo-live-0202", "visit-demo-1", view(1, "/demo/"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accepted").value(1));
    }

    @Test
    void servesTheDemoPage() throws Exception {
        mvc.perform(get("/demo/")).andExpect(status().isOk());
    }
}
