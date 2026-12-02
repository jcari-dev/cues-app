package dev.jcari.cues.support;

import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import dev.jcari.cues.IntegrationTest;
import dev.jcari.cues.ledger.Kind;
import dev.jcari.cues.ledger.LedgerService;
import dev.jcari.cues.ledger.NewStep;
import dev.jcari.cues.ledger.Source;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

class HoldTest extends IntegrationTest {

    private static final String PATH = "/api/support/accounts/hold-1/hold";

    @Autowired
    private LedgerService ledger;

    @Test
    void aHeldTrailOutlivesRetentionUntilItIsReleased() throws Exception {
        Instant old = Instant.now().minus(Duration.ofDays(100));
        Instant cutoff = Instant.now().minus(Duration.ofDays(90));
        ledger.append("hold-1", List.of(new NewStep("visit-hold:1", Source.BROWSER, Kind.CLICK, "cancel-subscription",
                "Cancel subscription", "visit-hold", 1, null, null, null, old)), old);

        mvc.perform(put(PATH).with(httpBasic(REP, REP_PASSWORD))).andExpect(status().isNoContent());
        mvc.perform(put(PATH).with(httpBasic(SECOND_REP, SECOND_REP_PASSWORD))).andExpect(status().isNoContent());
        ledger.prune(cutoff);

        assertEquals(1, clicks());
        mvc.perform(get("/api/support/accounts/hold-1/trail").with(httpBasic(REP, REP_PASSWORD)))
                .andExpect(jsonPath("$.hold.by").value(REP))
                .andExpect(jsonPath("$.entries[?(@.label == 'Put this trail on hold')].name").value(REP));

        mvc.perform(get("/api/support/accounts/hold-1/record").with(httpBasic(REP, REP_PASSWORD)))
                .andExpect(content().string(containsString("| Cues | rep: Put this trail on hold")));

        mvc.perform(delete(PATH).with(httpBasic(SECOND_REP, SECOND_REP_PASSWORD))).andExpect(status().isNoContent());
        ledger.prune(cutoff);

        assertEquals(0, clicks());
        assertTrue(ledger.verify("hold-1").intact());
        mvc.perform(get("/api/support/accounts/hold-1/trail").with(httpBasic(REP, REP_PASSWORD)))
                .andExpect(jsonPath("$.hold").isEmpty())
                .andExpect(jsonPath("$.entries[?(@.label == 'Released the hold')].name").value(SECOND_REP));
    }

    @Test
    void holdsNeedASignedInRepAndAKnownAccount() throws Exception {
        mvc.perform(put(PATH)).andExpect(status().isUnauthorized());
        mvc.perform(put("/api/support/accounts/nobody/hold").with(httpBasic(REP, REP_PASSWORD))).andExpect(status().isNotFound());
    }

    @Test
    void anotherSiteCannotPlaceOrReleaseAHold() throws Exception {
        for (String method : new String[] {"PUT", "DELETE"}) {
            mvc.perform(options(PATH).header("Origin", ORIGIN).header("Access-Control-Request-Method", method))
                    .andExpect(status().is4xxClientError());
        }
    }

    private int clicks() {
        return jdbc.sql("select count(*) from steps where account = 'hold-1' and kind = 'click'").query(Integer.class).single();
    }
}
