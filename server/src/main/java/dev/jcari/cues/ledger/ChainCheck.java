package dev.jcari.cues.ledger;

/**
 * The result of checking an account's chain.
 *
 * @param brokenAt the first step that failed the check, or {@code null} if the chain is intact
 * @param problem a sentence a support rep can read, or {@code null} if the chain is intact
 */
public record ChainCheck(boolean intact, int checked, Long brokenAt, String problem) {

    static ChainCheck intact(int checked) {
        return new ChainCheck(true, checked, null, null);
    }

    static ChainCheck broken(int checked, long seq, String problem) {
        return new ChainCheck(false, checked, seq, problem);
    }
}
