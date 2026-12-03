package dev.jcari.cues;

import dev.jcari.cues.client.CuesToken;
import java.time.Duration;
import java.time.Instant;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.junit.jupiter.Testcontainers;

/**
 * Runs the whole server against a real Postgres in a container. Skipped when Docker is not
 * available; CI always has it.
 */
@SpringBootTest(properties = {
    "spring.datasource.url=jdbc:tc:postgresql:17-alpine:///cues",
    "cues.signing-secret=" + IntegrationTest.SIGNING_SECRET,
    "cues.server-key=" + IntegrationTest.SERVER_KEY,
    "cues.allowed-origins=" + IntegrationTest.ORIGIN,
    "cues.admin.username=" + IntegrationTest.REP,
    "cues.admin.password=" + IntegrationTest.REP_PASSWORD,
    "cues.reps=" + IntegrationTest.SECOND_REP + ":" + IntegrationTest.SECOND_REP_PASSWORD,
})
@AutoConfigureMockMvc
@Testcontainers(disabledWithoutDocker = true)
public abstract class IntegrationTest {

    protected static final String SIGNING_SECRET = "test-signing-secret-test-signing-secret";
    protected static final String SERVER_KEY = "test-server-key-test-server-key";
    protected static final String ORIGIN = "https://myapp.test";
    protected static final String REP = "rep";
    protected static final String REP_PASSWORD = "rep-password-123";
    protected static final String SECOND_REP = "alice";
    protected static final String SECOND_REP_PASSWORD = "alice-password-123";

    @Autowired
    protected MockMvc mvc;

    @Autowired
    protected JdbcClient jdbc;

    protected static String tokenFor(String account) {
        return new CuesToken(SIGNING_SECRET).sign(account, Instant.now().plus(Duration.ofHours(1)));
    }

    /** A browser batch body with one or more steps written as JSON objects. */
    protected static String batch(String account, String visit, String... steps) {
        return "{\"v\":1,\"token\":\"" + tokenFor(account) + "\",\"visit\":\"" + visit + "\",\"steps\":["
                + String.join(",", steps) + "]}";
    }

    protected static String view(int n, String path) {
        return "{\"n\":" + n + ",\"id\":\"step" + n + "x\",\"t\":" + System.currentTimeMillis()
                + ",\"kind\":\"view\",\"name\":\"" + path + "\"}";
    }

    protected static String click(int n, String tag, String label) {
        return "{\"n\":" + n + ",\"id\":\"step" + n + "x\",\"t\":" + System.currentTimeMillis()
                + ",\"kind\":\"click\",\"name\":\"" + tag + "\",\"label\":\"" + label + "\"}";
    }

    protected static String response(int n, String tag, String label, int status, String requestId) {
        return "{\"n\":" + n + ",\"id\":\"step" + n + "x\",\"t\":" + System.currentTimeMillis()
                + ",\"kind\":\"response\",\"name\":\"" + tag + "\",\"label\":\"" + label + "\",\"status\":" + status + ",\"req\":\"" + requestId + "\"}";
    }
}
