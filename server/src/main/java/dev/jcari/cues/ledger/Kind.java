package dev.jcari.cues.ledger;

import java.util.Locale;

/** What a step records. */
public enum Kind {
    /** A page was opened. The name is the cleaned path. */
    VIEW,
    /** A button or link with a tag on it or around it was clicked. The name is the tag. */
    CLICK,
    /** The customer changed a form field with a tag on it or around it. The name is its tag; the value is never recorded. */
    CHANGE,
    /** The server answered a request that a tagged click started. The name is the click's tag. */
    RESPONSE,
    /** The app backend recorded something only it knows. */
    EVENT,
    /** A support rep opened, downloaded, held or released the trail. */
    ACCESS;

    public String dbValue() {
        return name().toLowerCase(Locale.ROOT);
    }

    static Kind fromDb(String value) {
        return valueOf(value.toUpperCase(Locale.ROOT));
    }
}
