package dev.jcari.cues.ingest;

import dev.jcari.cues.client.CuesToken;
import dev.jcari.cues.client.CuesToken.InvalidTokenException;
import dev.jcari.cues.config.CuesProperties;
import dev.jcari.cues.ingest.BrowserBatch.BrowserStep;
import dev.jcari.cues.ledger.Kind;
import dev.jcari.cues.ledger.LedgerService;
import dev.jcari.cues.ledger.NewStep;
import dev.jcari.cues.ledger.Source;
import dev.jcari.cues.web.ApiException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.StringJoiner;
import java.util.TreeMap;
import java.util.regex.Pattern;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

/** Validates and cleans incoming steps, then appends them to the ledger. */
@Service
public class IngestService {

    static final int MAX_STEPS = 50;
    static final int MAX_DETAIL_ENTRIES = 20;

    private static final Pattern VISIT = Pattern.compile("[A-Za-z0-9_-]{8,40}");
    private static final Pattern STEP_ID = Pattern.compile("[A-Za-z0-9_-]{6,40}");
    private static final Pattern REQUEST_ID = Pattern.compile("[A-Za-z0-9_.:/=+-]{1,100}");
    private static final Duration CLOCK_TOLERANCE = Duration.ofMinutes(5);

    private final CuesProperties properties;
    private final CuesToken tokens;
    private final LedgerService ledger;
    private final RateLimiter limiter;
    private final Clock clock;

    IngestService(CuesProperties properties, CuesToken tokens, LedgerService ledger, RateLimiter limiter, Clock clock) {
        this.properties = properties;
        this.tokens = tokens;
        this.ledger = ledger;
        this.limiter = limiter;
        this.clock = clock;
    }

    /**
     * @param ownOrigin this server's own origin; in demo mode its demo page may send steps too
     * @return how many new steps were stored
     */
    public int acceptBrowserBatch(String origin, String ownOrigin, BrowserBatch batch) {
        boolean demoPage = properties.demo() && origin != null && ownOrigin != null
                && CuesProperties.normalizeOrigin(origin).equals(CuesProperties.normalizeOrigin(ownOrigin));
        if (!demoPage) {
            if (properties.allowedOrigins().isEmpty()) {
                throw new ApiException(HttpStatus.FORBIDDEN,
                        "No sites are allowed yet. Set CUES_ALLOWED_ORIGINS to your site's origin, like https://myapp.com.");
            }
            if (!properties.allowsOrigin(origin)) {
                throw new ApiException(HttpStatus.FORBIDDEN,
                        "This site is not on the allowed list. Add its origin to CUES_ALLOWED_ORIGINS.");
            }
        }
        if (batch == null) {
            throw ApiException.badRequest("The request body is empty.");
        }
        if (batch.v() != null && batch.v() != 1) {
            throw ApiException.badRequest("This server speaks protocol version 1.");
        }
        Instant now = clock.instant();
        String account = verifyToken(batch.token(), now);
        if (!limiter.tryAcquire(account)) {
            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "Too many batches for this account. Wait and retry.");
        }
        if (batch.visit() == null || !VISIT.matcher(batch.visit()).matches()) {
            throw ApiException.badRequest("visit must be 8-40 letters, digits, '_' or '-'.");
        }
        List<BrowserStep> steps = batch.steps();
        if (steps == null || steps.isEmpty()) {
            throw ApiException.badRequest("steps must hold at least one step.");
        }
        if (steps.size() > MAX_STEPS) {
            throw new ApiException(HttpStatus.PAYLOAD_TOO_LARGE, "A batch can hold at most " + MAX_STEPS + " steps.");
        }
        if (!limiter.tryAcquireSteps(account, steps.size())) {
            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "Too many steps for this account today.");
        }
        List<NewStep> clean = new ArrayList<>(steps.size());
        for (BrowserStep step : steps) {
            clean.add(browserStep(batch.visit(), step, now));
        }
        return ledger.append(account, clean, now);
    }

    /** @return how many new steps were stored: 1, or 0 if this event id was already recorded */
    public int acceptServerEvent(String authorization, ServerEvent event) {
        requireServerKey(authorization);
        if (event == null) {
            throw ApiException.badRequest("The request body is empty.");
        }
        if (event.id() == null || !STEP_ID.matcher(event.id()).matches()) {
            throw ApiException.badRequest("id must be 6-40 letters, digits, '_' or '-'. A UUID works.");
        }
        if (event.account() == null || !CuesToken.ACCOUNT_PATTERN.matcher(event.account()).matches()) {
            throw ApiException.badRequest("account must be 1-64 letters, digits, '_', '.', ':' or '-'.");
        }
        String name = requireName(event.name(), "name");
        String requestId = requestId(event.requestId());
        if (requestId == null && event.requestId() != null) {
            throw ApiException.badRequest("requestId must be 1-100 letters, digits or any of '_.:/=+-'.");
        }
        NewStep step = new NewStep("srv:" + event.id(), Source.SERVER, Kind.EVENT, name, null, null, null, null,
                requestId, detail(event.data()), null);
        return ledger.append(event.account(), List.of(step), clock.instant());
    }

    private NewStep browserStep(String visit, BrowserStep step, Instant now) {
        if (step == null || step.n() == null || step.n() < 1 || step.n() > 1_000_000) {
            throw ApiException.badRequest("Each step needs a number n from 1 to 1000000.");
        }
        if (step.id() == null || !STEP_ID.matcher(step.id()).matches()) {
            throw ApiException.badRequest("Each step needs an id of 6-40 letters, digits, '_' or '-'.");
        }
        Kind kind = switch (String.valueOf(step.kind())) {
            case "view" -> Kind.VIEW;
            case "click" -> Kind.CLICK;
            case "change" -> Kind.CHANGE;
            case "response" -> Kind.RESPONSE;
            default -> throw ApiException.badRequest("kind must be view, click, change or response.");
        };
        String name = kind == Kind.VIEW ? Sanitizer.path(step.name()) : requireName(step.name(), "Tag");
        String label = kind != Kind.VIEW ? Sanitizer.label(step.label()) : null;
        Integer status = null;
        if (kind == Kind.RESPONSE) {
            if (step.status() == null || step.status() < 0 || step.status() > 599) {
                throw ApiException.badRequest("Response steps need a status from 0 to 599.");
            }
            status = step.status();
        }
        String requestId = kind == Kind.RESPONSE ? requestId(step.req()) : null;
        return new NewStep(visit + ":" + step.id(), Source.BROWSER, kind, name, label, visit, step.n(), status,
                requestId, null, clientTime(step.t(), now));
    }

    private String verifyToken(String token, Instant now) {
        try {
            return tokens.verify(token, now).account();
        } catch (InvalidTokenException e) {
            String message = switch (e.reason()) {
                case EXPIRED -> "The token expired. Have your backend put a fresh one on the page.";
                case BAD_SIGNATURE -> "The token was not signed with this server's CUES_SIGNING_SECRET.";
                case MALFORMED -> "The token is missing or malformed. Account ids are 1-64 letters, digits, '_', '.', ':' or '-'.";
            };
            throw new ApiException(HttpStatus.UNAUTHORIZED, message);
        }
    }

    private void requireServerKey(String authorization) {
        String expected = "Bearer " + properties.serverKey();
        if (authorization == null || !MessageDigest.isEqual(
                expected.getBytes(StandardCharsets.UTF_8), authorization.getBytes(StandardCharsets.UTF_8))) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "Send the header Authorization: Bearer <CUES_SERVER_KEY>.");
        }
    }

    private static String requireName(String value, String what) {
        if (!Sanitizer.isName(value)) {
            throw ApiException.badRequest(
                    what + " must be lowercase letters, digits, '.', '_' or '-', up to 64 characters.");
        }
        return value;
    }

    private static String requestId(String value) {
        return value != null && REQUEST_ID.matcher(value).matches() ? value : null;
    }

    /**
     * Ignores a browser time that is more than a few minutes off, so a customer cannot backdate a
     * click. The server's receive time is used instead.
     */
    private static Instant clientTime(Long epochMillis, Instant now) {
        if (epochMillis == null) {
            return null;
        }
        Instant time = Instant.ofEpochMilli(epochMillis);
        return Duration.between(time, now).abs().compareTo(CLOCK_TOLERANCE) <= 0 ? time : null;
    }

    /** Encodes data as sorted {@code key=value} lines so the stored form is stable for hashing. */
    private static String detail(Map<String, String> data) {
        if (data == null || data.isEmpty()) {
            return null;
        }
        if (data.size() > MAX_DETAIL_ENTRIES) {
            throw ApiException.badRequest("data can hold at most " + MAX_DETAIL_ENTRIES + " entries.");
        }
        StringJoiner lines = new StringJoiner("\n");
        for (Map.Entry<String, String> entry : new TreeMap<>(data).entrySet()) {
            String key = requireName(entry.getKey(), "Data keys");
            String value = Sanitizer.value(entry.getValue());
            if (value != null) {
                lines.add(key + "=" + value);
            }
        }
        return lines.length() == 0 ? null : lines.toString();
    }
}
