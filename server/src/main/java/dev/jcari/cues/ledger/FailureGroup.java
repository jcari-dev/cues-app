package dev.jcari.cues.ledger;

import java.time.Instant;

/**
 * Failed responses to one tag across accounts.
 *
 * @param status the latest status, 0 when the request got no answer
 * @param example the account with the latest failure
 */
public record FailureGroup(String tag, int status, int accounts, Instant firstAt, Instant lastAt, String example) {
}
