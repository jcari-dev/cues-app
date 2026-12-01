package dev.jcari.cues.ingest;

import java.util.Map;

/** An event recorded by the app backend. See {@code docs/protocol.md}. */
public record ServerEvent(String id, String account, String name, String requestId, Map<String, String> data) {
}
