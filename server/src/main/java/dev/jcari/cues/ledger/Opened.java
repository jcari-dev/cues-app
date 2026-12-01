package dev.jcari.cues.ledger;

import java.time.Instant;

/** An account a rep opened, and when they last did. */
public record Opened(String account, Instant at) {
}
