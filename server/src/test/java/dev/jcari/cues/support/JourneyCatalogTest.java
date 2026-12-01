package dev.jcari.cues.support;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.Test;

class JourneyCatalogTest {

    private final ObjectMapper json = new ObjectMapper();

    @Test
    void demoModeUsesTheBundledJourneysAndOtherwiseThereAreNone() {
        assertEquals("Cancel subscription", new JourneyCatalog(json, "", true).journeys().getFirst().name());
        assertEquals(List.of(), new JourneyCatalog(json, "", false).journeys());
    }

    @Test
    void aBadFileSaysWhatToFix() {
        String bad = "{\"journeys\":[{\"id\":\"cancel\",\"name\":\"Cancel\",\"steps\":["
                + "{\"server\":\"cancellation-saved\",\"says\":\"Saved\"},{\"tag\":\"cancel-confirm\",\"says\":\"Confirmed\"}]}]}";

        String message = assertThrows(IllegalStateException.class, () -> JourneyCatalog.parse(json,
                () -> new ByteArrayInputStream(bad.getBytes(StandardCharsets.UTF_8)))).getMessage();

        assertTrue(message.contains("must start with a tag"));
    }
}
