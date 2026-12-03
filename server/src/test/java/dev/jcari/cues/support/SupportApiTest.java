package dev.jcari.cues.support;

import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import dev.jcari.cues.IntegrationTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

class SupportApiTest extends IntegrationTest {

    private static final String ACCOUNT = "support-1";

    @BeforeEach
    void recordATrail() throws Exception {
        mvc.perform(post("/v1/steps").header("Origin", ORIGIN).contentType(MediaType.TEXT_PLAIN)
                .content(batch(ACCOUNT, "visit-support-1",
                        view(1, "/account/plan"),
                        click(2, "cancel-subscription", "Cancel subscription"),
                        click(4, "cancel-confirm", "Confirm cancellation"),
                        response(5, "cancel-confirm", "Confirm cancellation", 500, "req_8f2a"))));
    }

    @Test
    void trailNeedsASignedInRep() throws Exception {
        mvc.perform(get("/api/support/accounts/" + ACCOUNT + "/trail")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/support/accounts/" + ACCOUNT + "/trail").with(httpBasic(REP, "wrong-password")))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void guessingPasswordsIsCutOffForThatAddressOnly() throws Exception {
        String path = "/api/support/accounts/" + ACCOUNT + "/trail";
        for (int i = 0; i < 20; i++) {
            mvc.perform(get(path).with(from("203.0.113.9")).with(httpBasic(REP, "wrong-password"))).andExpect(status().isUnauthorized());
        }
        mvc.perform(get(path).with(from("203.0.113.9")).with(httpBasic(REP, REP_PASSWORD))).andExpect(status().isTooManyRequests());
        mvc.perform(get(path).with(httpBasic(REP, REP_PASSWORD))).andExpect(status().isOk());
    }

    @Test
    void signingInStartsNoSession() throws Exception {
        assertNull(mvc.perform(get("/api/support/accounts/" + ACCOUNT + "/trail").with(httpBasic(REP, REP_PASSWORD))).andReturn().getRequest().getSession(false));
    }

    private static RequestPostProcessor from(String address) {
        return request -> {
            request.setRemoteAddr(address);
            return request;
        };
    }

    @Test
    void trailShowsTheVerdictGapAndChain() throws Exception {
        mvc.perform(get("/api/support/accounts/" + ACCOUNT + "/trail").with(httpBasic(REP, REP_PASSWORD)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.summary.tone").value("fail"))
                .andExpect(jsonPath("$.summary.title").value("Cancel confirm: failed at “Confirm cancellation”."))
                .andExpect(jsonPath("$.chain.intact").value(true))
                .andExpect(jsonPath("$.entries[?(@.type == 'gap')].missing").value(1))
                .andExpect(jsonPath("$.entries[?(@.kind == 'access')].name").value(REP));
    }

    @Test
    void anotherSiteCannotMakeARepsBrowserReadOrWriteATrail() throws Exception {
        mvc.perform(get("/api/support/accounts/" + ACCOUNT + "/record").header("Sec-Fetch-Site", "same-site").with(httpBasic(REP, REP_PASSWORD)))
                .andExpect(status().isForbidden());
    }

    @Test
    void repeatedViewsAreLoggedOnce() throws Exception {
        for (int i = 0; i < 3; i++) {
            mvc.perform(get("/api/support/accounts/" + ACCOUNT + "/trail").with(httpBasic(REP, REP_PASSWORD)))
                    .andExpect(status().isOk());
        }

        Long accesses = jdbc.sql("select count(*) from steps where account = :account and kind = 'access'")
                .param("account", ACCOUNT).query(Long.class).single();
        assertEquals(1L, accesses);
    }

    @Test
    void eachRepIsNamedInTheAccessLog() throws Exception {
        String account = "support-second-rep";
        mvc.perform(post("/v1/steps").header("Origin", ORIGIN).contentType(MediaType.TEXT_PLAIN)
                .content(batch(account, "visit-support-2", view(1, "/account/plan"))));

        mvc.perform(get("/api/support/accounts/" + account + "/trail").with(httpBasic(SECOND_REP, SECOND_REP_PASSWORD)))
                .andExpect(status().isOk());
        mvc.perform(get("/api/support/accounts/" + account + "/trail").with(httpBasic(REP, REP_PASSWORD)))
                .andExpect(jsonPath("$.entries[?(@.kind == 'access')].name").value(containsInAnyOrder(SECOND_REP, REP)));
    }

    @Test
    void badParametersExplainThemselves() throws Exception {
        mvc.perform(get("/api/support/accounts/" + ACCOUNT + "/trail").param("tz", "Mars/Olympus").with(httpBasic(REP, REP_PASSWORD)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("tz must be a time zone like America/New_York."));
        mvc.perform(get("/api/support/accounts/has space/trail").with(httpBasic(REP, REP_PASSWORD)))
                .andExpect(status().isBadRequest());
    }
}
