package dev.jcari.cues.ledger;

import java.util.Locale;

/** What a step records. */
public enum Kind {
    /** A page was opened. The name is the cleaned path. */
    VIEW,
    /** A tagged element was clicked. The name is its tag. */
    CLICK,
    /** The server answered a request that a tagged click started. The name is the click's tag. */
    RESPONSE,
    /** The app backend recorded something only it knows. */
    EVENT,
    /** A support rep opened the trail. */
    ACCESS;

    public String dbValue() {
        return name().toLowerCase(Locale.ROOT);
    }

    static Kind fromDb(String value) {
        return valueOf(value.toUpperCase(Locale.ROOT));
    }
}
