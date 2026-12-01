package dev.jcari.cues.client;

import java.io.Serial;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.time.DateTimeException;
import java.time.Instant;
import java.util.Base64;
import java.util.Objects;
import java.util.regex.Pattern;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/**
 * Short-lived token that tells a Cues server which account a browser is recording for.
 *
 * <p>Format: {@code v1.<payload>.<signature>}. The payload is the base64url encoding of
 * {@code account + "\n" + expiryEpochSeconds}; the signature is HMAC-SHA256 over
 * {@code "v1." + payload} with the secret shared by the app backend and the Cues server.
 */
public final class CuesToken {

    /** Account identifiers accepted in tokens and stored in the ledger. */
    public static final Pattern ACCOUNT_PATTERN = Pattern.compile("[A-Za-z0-9_.:-]{1,64}");

    private static final String VERSION = "v1";
    private static final String ALGORITHM = "HmacSHA256";
    private static final int MIN_SECRET_BYTES = 32;
    private static final Base64.Encoder ENCODER = Base64.getUrlEncoder().withoutPadding();
    private static final Base64.Decoder DECODER = Base64.getUrlDecoder();

    private final SecretKeySpec key;

    public CuesToken(String secret) {
        Objects.requireNonNull(secret, "secret");
        byte[] bytes = secret.getBytes(StandardCharsets.UTF_8);
        if (bytes.length < MIN_SECRET_BYTES) {
            throw new IllegalArgumentException(
                    "The signing secret must be at least " + MIN_SECRET_BYTES + " bytes long");
        }
        this.key = new SecretKeySpec(bytes, ALGORITHM);
    }

    /** Signs a token for {@code account} that stops working at {@code expiresAt}. */
    public String sign(String account, Instant expiresAt) {
        requireAccount(account);
        Objects.requireNonNull(expiresAt, "expiresAt");
        String claims = account + "\n" + expiresAt.getEpochSecond();
        String signed = VERSION + "." + ENCODER.encodeToString(claims.getBytes(StandardCharsets.UTF_8));
        return signed + "." + ENCODER.encodeToString(mac(signed));
    }

    /**
     * Checks the signature and expiry of {@code token}.
     *
     * @throws InvalidTokenException if the token is malformed, signed with another secret, or expired
     */
    public Claims verify(String token, Instant now) {
        Objects.requireNonNull(now, "now");
        if (token == null) {
            throw new InvalidTokenException(Reason.MALFORMED);
        }
        String[] parts = token.split("\\.", -1);
        if (parts.length != 3 || !VERSION.equals(parts[0])) {
            throw new InvalidTokenException(Reason.MALFORMED);
        }
        byte[] signature = decode(parts[2]);
        if (!MessageDigest.isEqual(mac(parts[0] + "." + parts[1]), signature)) {
            throw new InvalidTokenException(Reason.BAD_SIGNATURE);
        }
        String claims = new String(decode(parts[1]), StandardCharsets.UTF_8);
        int split = claims.indexOf('\n');
        if (split < 0) {
            throw new InvalidTokenException(Reason.MALFORMED);
        }
        String account = claims.substring(0, split);
        if (!ACCOUNT_PATTERN.matcher(account).matches()) {
            throw new InvalidTokenException(Reason.MALFORMED);
        }
        Instant expiresAt = parseExpiry(claims.substring(split + 1));
        if (!now.isBefore(expiresAt)) {
            throw new InvalidTokenException(Reason.EXPIRED);
        }
        return new Claims(account, expiresAt);
    }

    static void requireAccount(String account) {
        if (account == null || !ACCOUNT_PATTERN.matcher(account).matches()) {
            throw new IllegalArgumentException(
                    "Account ids must be 1-64 letters, digits, '_', '.', ':' or '-'");
        }
    }

    private byte[] mac(String data) {
        try {
            Mac mac = Mac.getInstance(ALGORITHM);
            mac.init(key);
            return mac.doFinal(data.getBytes(StandardCharsets.UTF_8));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(ALGORITHM + " is not available", e);
        }
    }

    private static byte[] decode(String part) {
        try {
            return DECODER.decode(part);
        } catch (IllegalArgumentException e) {
            throw new InvalidTokenException(Reason.MALFORMED);
        }
    }

    private static Instant parseExpiry(String value) {
        try {
            return Instant.ofEpochSecond(Long.parseLong(value));
        } catch (NumberFormatException | DateTimeException e) {
            throw new InvalidTokenException(Reason.MALFORMED);
        }
    }

    /** The verified contents of a token. */
    public record Claims(String account, Instant expiresAt) {
    }

    /** Why a token was rejected. */
    public enum Reason {
        MALFORMED,
        BAD_SIGNATURE,
        EXPIRED
    }

    /** Thrown when a token cannot be trusted. */
    public static final class InvalidTokenException extends RuntimeException {

        @Serial
        private static final long serialVersionUID = 1L;

        private final Reason reason;

        public InvalidTokenException(Reason reason) {
            super("Invalid token: " + reason);
            this.reason = reason;
        }

        public Reason reason() {
            return reason;
        }
    }
}
