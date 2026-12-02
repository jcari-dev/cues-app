package dev.jcari.cues.ledger;

import java.time.Instant;

/** Who put an account's trail on hold, and when. Retention skips a held account. */
public record Hold(String by, Instant at) {
}
