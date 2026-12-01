package dev.jcari.cues.ledger;

import java.time.Instant;
import java.util.Objects;

/**
 * A cleaned step that is ready to be appended to an account's chain.
 *
 * @param uid unique per account; appending the same uid twice keeps the first copy
 * @param detail sorted {@code key=value} lines, or {@code null}
 * @param clientTime when the browser says the step happened, or {@code null}
 */
public record NewStep(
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
        Instant clientTime) {

    public NewStep {
        Objects.requireNonNull(uid, "uid");
        Objects.requireNonNull(source, "source");
        Objects.requireNonNull(kind, "kind");
        Objects.requireNonNull(name, "name");
    }
}
