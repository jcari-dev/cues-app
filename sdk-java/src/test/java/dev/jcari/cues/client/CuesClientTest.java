package dev.jcari.cues.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.Map;
import org.junit.jupiter.api.Test;

class CuesClientTest {

    @Test
    void eventBodyIsStableJsonWithSortedData() {
        String body = CuesClient.eventBody("e1", "4812", "renewal-skipped", "req_1",
                Map.of("reason", "subscription cancelled", "plan", "pro"));

        assertEquals("{\"id\":\"e1\",\"account\":\"4812\",\"name\":\"renewal-skipped\",\"requestId\":\"req_1\","
                + "\"data\":{\"plan\":\"pro\",\"reason\":\"subscription cancelled\"}}", body);
    }

    @Test
    void eventBodyEscapesValues() {
        String body = CuesClient.eventBody("e1", "4812", "note", null, Map.of("text", "a \"quote\"\nline"));

        assertEquals("{\"id\":\"e1\",\"account\":\"4812\",\"name\":\"note\","
                + "\"data\":{\"text\":\"a \\\"quote\\\"\\nline\"}}", body);
    }

    @Test
    void invalidEventNamesAreRefused() {
        assertThrows(IllegalArgumentException.class,
                () -> CuesClient.eventBody("e1", "4812", "Renewal Skipped", null, Map.of()));
    }
}
