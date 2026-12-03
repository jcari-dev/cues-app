package dev.jcari.cues.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.net.URI;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletionException;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.Test;

class CuesClientTest {

    @Test
    void anEventIsSentAgainUnchangedAfterAServerErrorButNotAfterARefusal() throws Exception {
        List<String> bodies = new CopyOnWriteArrayList<>();
        HttpServer server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
        server.createContext("/", exchange -> {
            bodies.add(new String(exchange.getRequestBody().readAllBytes()));
            exchange.sendResponseHeaders(bodies.size() == 1 ? 503 : bodies.size() == 2 ? 200 : 400, -1);
            exchange.close();
        });
        server.start();
        try {
            CuesClient cues = new CuesClient(URI.create("http://localhost:" + server.getAddress().getPort()),
                    "test-server-key-test-server-key", "test-signing-secret-test-signing-secret");
            cues.record("4812", "cancel-subscription", "req_1", Map.of()).join();
            assertEquals(2, bodies.size());
            assertEquals(bodies.get(0), bodies.get(1));

            assertThrows(CompletionException.class, () -> cues.record("4812", "cancel-subscription", Map.of()).join());
            assertEquals(3, bodies.size());
            assertTrue(cues.record("ana@example.com", "cancel-subscription", Map.of()).isCompletedExceptionally());
        } finally {
            server.stop(0);
        }
    }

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
