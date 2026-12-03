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
import java.util.concurrent.TimeUnit;
import java.util.function.Function;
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
    private static final int[] RETRY_SECONDS = {1, 5, 30};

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

    /** Records a server-side event that is not tied to a request. */
    public CompletableFuture<Void> record(String account, String name, Map<String, String> data) {
        return record(account, name, null, data);
    }

    /**
     * Records a server-side event tied to one of your request ids, so the support view can match it
     * to the browser click that caused it. Sent again up to 3 times when the Cues server fails or
     * does not answer. The returned future fails if it was never recorded.
     */
    public CompletableFuture<Void> record(String account, String name, String requestId, Map<String, String> data) {
        String body = eventBody(UUID.randomUUID().toString(), account, name, requestId, data);
        HttpRequest request = HttpRequest.newBuilder(eventsUri)
                .timeout(REQUEST_TIMEOUT)
                .header("Authorization", "Bearer " + serverKey)
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body))
                .build();
        return send(request, 0);
    }

    /** The same id goes out every time, so the server stores the event once. */
    private CompletableFuture<Void> send(HttpRequest request, int retries) {
        return http.sendAsync(request, HttpResponse.BodyHandlers.discarding())
                .handle((response, noAnswer) -> {
                    int status = noAnswer != null ? 0 : response.statusCode();
                    if (status / 100 == 2) {
                        return CompletableFuture.<Void>completedFuture(null);
                    }
                    if (retries < RETRY_SECONDS.length && (status == 0 || status == 429 || status >= 500)) {
                        return CompletableFuture.supplyAsync(() -> send(request, retries + 1),
                                        CompletableFuture.delayedExecutor(RETRY_SECONDS[retries], TimeUnit.SECONDS))
                                .thenCompose(Function.identity());
                    }
                    return CompletableFuture.<Void>failedFuture(noAnswer != null ? noAnswer : new CuesException("Cues server answered " + status));
                })
                .thenCompose(Function.identity());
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
