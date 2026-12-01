package dev.jcari.cues.ledger;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.time.temporal.ChronoUnit;

/**
 * Computes step hashes. Each hash is SHA-256 over the previous hash plus a canonical encoding of
 * the step, so changing, removing or reordering any stored step breaks every hash after it.
 */
public final class HashChain {

    /** The previous hash of an account's very first step. */
    public static final byte[] GENESIS = new byte[32];

    private static final char SEPARATOR = '\u001f';
    private static final String NULL = "\u0000";

    private HashChain() {
    }

    public static byte[] hash(Step step) {
        MessageDigest sha256 = sha256();
        sha256.update(step.prevHash());
        sha256.update(canonical(step).getBytes(StandardCharsets.UTF_8));
        return sha256.digest();
    }

    /** Instants are stored with microsecond precision, so hashing must use the same precision. */
    public static Instant truncate(Instant instant) {
        return instant == null ? null : instant.truncatedTo(ChronoUnit.MICROS);
    }

    static String canonical(Step step) {
        return String.join(String.valueOf(SEPARATOR),
                step.account(),
                Long.toString(step.seq()),
                step.uid(),
                step.source().dbValue(),
                step.kind().dbValue(),
                step.name(),
                text(step.label()),
                text(step.visit()),
                text(step.visitN()),
                text(step.status()),
                text(step.requestId()),
                text(step.detail()),
                micros(step.clientTime()),
                micros(step.receivedAt()));
    }

    private static String text(Object value) {
        return value == null ? NULL : value.toString();
    }

    private static String micros(Instant instant) {
        return instant == null ? NULL : Long.toString(ChronoUnit.MICROS.between(Instant.EPOCH, instant));
    }

    private static MessageDigest sha256() {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is not available", e);
        }
    }
}
