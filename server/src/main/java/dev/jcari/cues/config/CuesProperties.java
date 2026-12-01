package dev.jcari.cues.config;

import dev.jcari.cues.ingest.Sanitizer;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Settings read from {@code CUES_*} environment variables. Invalid values stop the server at
 * startup with a message that names the variable to fix.
 */
@ConfigurationProperties("cues")
public record CuesProperties(
        String signingSecret,
        String serverKey,
        @DefaultValue List<String> allowedOrigins,
        @DefaultValue("90") int retentionDays,
        @DefaultValue("false") boolean demo,
        @DefaultValue Admin admin,
        @DefaultValue List<String> reps) {

    private static final Pattern REP_NAME = Pattern.compile("[a-z0-9][a-z0-9._-]{0,63}");
    private static final String BCRYPT_PREFIX = "{bcrypt}";

    public CuesProperties {
        require(signingSecret != null && signingSecret.getBytes(StandardCharsets.UTF_8).length >= 32,
                "CUES_SIGNING_SECRET must be at least 32 characters. Generate one with: openssl rand -hex 32");
        require(serverKey != null && serverKey.length() >= 24,
                "CUES_SERVER_KEY must be at least 24 characters. Generate one with: openssl rand -hex 24");
        require(retentionDays >= 1, "CUES_RETENTION_DAYS must be 1 or more");
        allowedOrigins = allowedOrigins.stream()
                .map(String::strip)
                .filter(origin -> !origin.isEmpty())
                .map(CuesProperties::normalizeOrigin)
                .toList();
        reps = reps.stream().map(String::strip).filter(rep -> !rep.isEmpty()).toList();
        // Compared as stored in the access log, where runs of 6 or more digits are masked.
        Set<String> names = new HashSet<>(Set.of(Sanitizer.label(admin.username())));
        for (String rep : reps) {
            int colon = rep.indexOf(':');
            String name = colon < 0 ? rep : rep.substring(0, colon);
            String password = colon < 0 ? "" : rep.substring(colon + 1);
            require(REP_NAME.matcher(name).matches(),
                    "CUES_REPS: \"" + name + "\" must be 1-64 lowercase letters, digits, '.', '_' or '-'");
            require(password.startsWith(BCRYPT_PREFIX) || password.length() >= 12,
                    "CUES_REPS: the password for " + name + " must be at least 12 characters or a {bcrypt} hash");
            require(names.add(Sanitizer.label(name)), "CUES_REPS: " + name
                    + " is listed more than once, or matches another sign-in once runs of 6 or more digits are hidden");
        }
    }

    /**
     * Support rep sign-ins from {@code CUES_REPS}, written as {@code name:password} pairs separated
     * by commas. A password may be stored as a {@code {bcrypt}} hash instead of plain text.
     */
    public Map<String, String> repLogins() {
        Map<String, String> logins = new LinkedHashMap<>();
        for (String rep : reps) {
            int colon = rep.indexOf(':');
            logins.put(rep.substring(0, colon), rep.substring(colon + 1));
        }
        return logins;
    }

    /** Whether a configured password is already hashed and must not be encoded again. */
    public static boolean isHashed(String password) {
        return password.startsWith(BCRYPT_PREFIX);
    }

    /** Whether batches from this browser origin are accepted. */
    public boolean allowsOrigin(String origin) {
        return origin != null && allowedOrigins.contains(normalizeOrigin(origin));
    }

    public static String normalizeOrigin(String origin) {
        String normalized = origin.strip().toLowerCase(Locale.ROOT);
        return normalized.endsWith("/") ? normalized.substring(0, normalized.length() - 1) : normalized;
    }

    private static void require(boolean condition, String message) {
        if (!condition) {
            throw new IllegalStateException(message);
        }
    }

    /** The first support rep account. Add one sign-in per rep with {@code CUES_REPS}. */
    public record Admin(@DefaultValue("admin") String username, String password) {

        public Admin {
            require(password != null && password.length() >= 12,
                    "CUES_ADMIN_PASSWORD must be at least 12 characters");
        }
    }
}
