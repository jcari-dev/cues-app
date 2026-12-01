package dev.jcari.cues.client;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Clock;
import java.time.Duration;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.regex.Pattern;

/**
 * Lets an app backend sign browser tokens and record events that only the server knows about,
 * such as a renewal that was skipped.
 *
 * <pre>{@code
 * CuesClient cues = new CuesClient(URI.create("https://cues.myapp.com"), serverKey, signingSecret);
 * String token = cues.tokenFor(account, Duration.ofHours(1));
 * cues.record(account, "renewal-skipped", Map.of("reason", "subscription cancelled"));
 * }</pre>
 */
public final class CuesClient {

    private static final Pattern NAME_PATTERN = Pattern.compile("[a-z0-9][a-z0-9._-]{0,63}");
    private static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(10);

    private final URI eventsUri;
    private final String serverKey;
    private final CuesToken tokens;
    private final HttpClient http;
    private final Clock clock;

    public CuesClient(URI baseUri, String serverKey, String signingSecret) {
        this(baseUri, serverKey, signingSecret,
                HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build(),
                Clock.systemUTC());
    }

    public CuesClient(URI baseUri, String serverKey, String signingSecret, HttpClient http, Clock clock) {
        this.eventsUri = Objects.requireNonNull(baseUri, "baseUri").resolve("/v1/server-events");
        this.serverKey = Objects.requireNonNull(serverKey, "serverKey");
        this.tokens = new CuesToken(signingSecret);
        this.http = Objects.requireNonNull(http, "http");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    /** Signs a token to put on the page for the logged-in {@code account}. */
    public String tokenFor(String account, Duration ttl) {
        return tokens.sign(account, clock.instant().plus(ttl));
    }

    /** Records a server-side event. The returned future fails if the Cues server rejects it. */
    public CompletableFuture<Void> record(String account, String name, Map<String, String> data) {
        return record(account, name, null, data);
    }

    /**
     * Records a server-side event tied to one of your request ids, so the support view can match it
     * to the browser click that caused it.
     */
    public CompletableFuture<Void> record(String account, String name, String requestId, Map<String, String> data) {
        String body = eventBody(UUID.randomUUID().toString(), account, name, requestId, data);
        HttpRequest request = HttpRequest.newBuilder(eventsUri)
                .timeout(REQUEST_TIMEOUT)
                .header("Authorization", "Bearer " + serverKey)
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body))
                .build();
        return http.sendAsync(request, HttpResponse.BodyHandlers.discarding())
                .thenAccept(response -> {
                    if (response.statusCode() / 100 != 2) {
                        throw new CuesException("Cues server answered " + response.statusCode());
                    }
                });
    }

    static String eventBody(String id, String account, String name, String requestId, Map<String, String> data) {
        CuesToken.requireAccount(account);
        if (name == null || !NAME_PATTERN.matcher(name).matches()) {
            throw new IllegalArgumentException(
                    "Event names must be lowercase letters, digits, '.', '_' or '-', up to 64 characters");
        }
        StringBuilder json = new StringBuilder(128)
                .append("{\"id\":").append(Json.quote(id))
                .append(",\"account\":").append(Json.quote(account))
                .append(",\"name\":").append(Json.quote(name));
        if (requestId != null) {
            json.append(",\"requestId\":").append(Json.quote(requestId));
        }
        json.append(",\"data\":{");
        if (data != null) {
            boolean first = true;
            for (Map.Entry<String, String> entry : new TreeMap<>(data).entrySet()) {
                if (!first) {
                    json.append(',');
                }
                json.append(Json.quote(entry.getKey())).append(':').append(Json.quote(entry.getValue()));
                first = false;
            }
        }
        return json.append("}}").toString();
    }
}
