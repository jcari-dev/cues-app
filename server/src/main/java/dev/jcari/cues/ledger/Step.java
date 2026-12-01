package dev.jcari.cues.ledger;

import java.time.Instant;

/**
 * One stored step. {@code hash} covers every other field, including {@code prevHash}, which links
 * the step to the one before it in the same account.
 */
public record Step(
        String account,
        long seq,
        String uid,
        Source source,
        Kind kind,
        String name,
        String label,
        String visit,
        Integer visitN,
        Integer status,
        String requestId,
        String detail,
        Instant clientTime,
        Instant receivedAt,
        byte[] prevHash,
        byte[] hash) {

    /** When the step happened: the browser's clock if it sent one, otherwise the server's. */
    public Instant occurredAt() {
        return clientTime != null ? clientTime : receivedAt;
    }

    Step withHash(byte[] newHash) {
        return new Step(account, seq, uid, source, kind, name, label, visit, visitN, status, requestId,
                detail, clientTime, receivedAt, prevHash, newHash);
    }
}
