package dev.jcari.cues.ingest;

import java.util.List;

/** A batch of steps sent by the browser script. See {@code docs/protocol.md}. */
public record BrowserBatch(Integer v, String token, String visit, List<BrowserStep> steps) {

    /**
     * @param n the step's number within its visit, starting at 1
     * @param t the browser's clock in epoch milliseconds
     * @param req the app's request id from the {@code X-Request-Id} response header
     */
    public record BrowserStep(
            Integer n,
            String id,
            Long t,
            String kind,
            String name,
            String label,
            Integer status,
            String req) {
    }
}
