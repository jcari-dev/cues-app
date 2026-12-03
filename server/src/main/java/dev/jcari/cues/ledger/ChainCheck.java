package dev.jcari.cues.ledger;

/**
 * The result of checking an account's chain.
 *
 * @param problem a sentence a support rep can read, or {@code null} if the chain is intact
 */
public record ChainCheck(boolean intact, int checked, String problem) {

    static ChainCheck intact(int checked) {
        return new ChainCheck(true, checked, null);
    }

    static ChainCheck broken(int checked, String problem) {
        return new ChainCheck(false, checked, problem);
    }
}
