package dev.jcari.cues.demo;

import dev.jcari.cues.client.CuesToken;
import dev.jcari.cues.config.CuesProperties;
import dev.jcari.cues.ingest.IngestService;
import dev.jcari.cues.ingest.ServerEvent;
import dev.jcari.cues.web.ApiException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.util.HexFormat;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Pattern;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * The backend of the demo page, standing in for a real app's backend: it signs tokens for demo
 * accounts and handles the cancel button the same way a real app would, recording a server event
 * when the cancellation is saved. Only exists when {@code CUES_DEMO} is on.
 */
@RestController
@RequestMapping("/demo/api")
@ConditionalOnProperty(name = "cues.demo", havingValue = "true")
class DemoController {

    static final Pattern DEMO_ACCOUNT = Pattern.compile("demo-live-\\d{4}");
    private static final Duration TOKEN_LIFETIME = Duration.ofHours(1);

    private final CuesToken tokens;
    private final IngestService ingest;
    private final CuesProperties properties;
    private final Clock clock;
    private final SecureRandom random = new SecureRandom();

    DemoController(CuesToken tokens, IngestService ingest, CuesProperties properties, Clock clock) {
        this.tokens = tokens;
        this.ingest = ingest;
        this.properties = properties;
        this.clock = clock;
    }

    record Session(String account, String token) {
    }

    record CancelRequest(String account, boolean fail) {
    }

    /** Signs a token for the visitor's demo account, picking a new account when none is given. */
    @GetMapping("/session")
    Session session(@RequestParam(required = false) String account) {
        String chosen = account != null && DEMO_ACCOUNT.matcher(account).matches()
                ? account
                : "demo-live-%04d".formatted(random.nextInt(10_000));
        return new Session(chosen, tokens.sign(chosen, clock.instant().plus(TOKEN_LIFETIME)));
    }

    /**
     * Cancels the demo subscription, or fails on purpose when asked, so the support view has both
     * outcomes to show. Like a real backend, it records a server event only when the change is saved.
     */
    @PostMapping("/cancel")
    ResponseEntity<Map<String, String>> cancel(@RequestBody CancelRequest request) {
        if (request.account() == null || !DEMO_ACCOUNT.matcher(request.account()).matches()) {
            throw ApiException.badRequest("account must look like demo-live-1234.");
        }
        String requestId = "req_" + HexFormat.of().formatHex(random.generateSeed(4));
        if (request.fail()) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .header("x-request-id", requestId)
                    .body(Map.of("error", "The subscription service did not answer. Nothing was changed."));
        }
        ingest.acceptServerEvent("Bearer " + properties.serverKey(), new ServerEvent(
                UUID.randomUUID().toString(), request.account(), "cancel-subscription", requestId,
                Map.of("plan", "plus", "renewal", "off")));
        return ResponseEntity.ok()
                .header("x-request-id", requestId)
                .body(Map.of("status", "cancelled"));
    }
}
