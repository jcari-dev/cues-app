package dev.jcari.cues.client;

import java.io.Serial;

/** Thrown when the Cues server rejects a request from {@link CuesClient}. */
public final class CuesException extends RuntimeException {

    @Serial
    private static final long serialVersionUID = 1L;

    public CuesException(String message) {
        super(message);
    }
}
