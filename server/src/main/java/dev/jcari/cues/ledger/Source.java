package dev.jcari.cues.ledger;

import java.util.Locale;

/** Who reported a step. Server records outrank browser steps when the two disagree. */
public enum Source {
    BROWSER,
    SERVER,
    SYSTEM;

    public String dbValue() {
        return name().toLowerCase(Locale.ROOT);
    }

    static Source fromDb(String value) {
        return valueOf(value.toUpperCase(Locale.ROOT));
    }
}
