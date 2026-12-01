package dev.jcari.cues;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

/**
 * Sends steps full of planted personal data, as a tampered or careless page could, then scans every
 * text and binary column in the database. Any planted value found fails the build.
 */
class PrivacyTest extends IntegrationTest {

    private static final List<String> PLANTED = List.of(
            "jo.planted@example.com",
            "4111111111111111",
            "4111 1111 1111 1111",
            "555-867-5309",
            "hunter2-planted-password",
            "ref=planted-query");

    @Test
    void plantedPersonalDataNeverReachesTheDatabase() throws Exception {
        String account = "privacy-1";
        String body = batch(account, "visit-privacy-1",
                view(1, "/users/jo.planted@example.com/plan?ref=planted-query&pw=hunter2-planted-password"),
                view(2, "/cards/4111111111111111"),
                click(3, "update-card", "Use card 4111 1111 1111 1111 for jo.planted@example.com"),
                click(4, "call-me", "Call 555-867-5309"));
        mvc.perform(post("/v1/steps").header("Origin", ORIGIN).contentType(MediaType.TEXT_PLAIN).content(body))
                .andExpect(status().isOk());

        String event = "{\"id\":\"event-privacy-1\",\"account\":\"" + account + "\",\"name\":\"card-updated\","
                + "\"data\":{\"card\":\"4111 1111 1111 1111\",\"email\":\"jo.planted@example.com\"}}";
        mvc.perform(post("/v1/server-events").header("Authorization", "Bearer " + SERVER_KEY)
                        .contentType(MediaType.APPLICATION_JSON).content(event))
                .andExpect(status().isOk());

        assertEquals(List.of(), findPlantedValues());
    }

    private List<String> findPlantedValues() {
        List<Map<String, Object>> columns = jdbc.sql("""
                select table_name, column_name, data_type from information_schema.columns
                where table_schema = 'public' and data_type in ('text', 'character varying', 'bytea')
                  and table_name <> 'flyway_schema_history'
                """).query().listOfRows();
        List<String> found = new ArrayList<>();
        for (Map<String, Object> column : columns) {
            String table = (String) column.get("table_name");
            String name = (String) column.get("column_name");
            for (Object value : jdbc.sql("select \"" + name + "\" from \"" + table + "\"").query().singleColumn()) {
                String text = value instanceof byte[] bytes ? new String(bytes, StandardCharsets.ISO_8859_1) : String.valueOf(value);
                for (String planted : PLANTED) {
                    if (text.contains(planted)) {
                        found.add(table + "." + name + " contains " + planted);
                    }
                }
            }
        }
        return found;
    }
}
