package dev.jcari.cues.ledger;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.time.Instant;
import java.util.Arrays;
import org.junit.jupiter.api.Test;

class HashChainTest {

    private static final Instant AT = Instant.parse("2026-11-03T17:55:21.123456Z");

    private static Step step(String name, byte[] previous) {
        return new Step("4812", 1, "v:1", Source.BROWSER, Kind.CLICK, name, "Confirm", "visit1", 1, null, null,
                null, AT, AT, previous, null);
    }

    @Test
    void sameStepHashesTheSame() {
        assertArrayEquals(HashChain.hash(step("cancel-confirm", HashChain.GENESIS)),
                HashChain.hash(step("cancel-confirm", HashChain.GENESIS)));
    }

    @Test
    void anyFieldChangeChangesTheHash() {
        byte[] original = HashChain.hash(step("cancel-confirm", HashChain.GENESIS));

        assertFalse(Arrays.equals(original, HashChain.hash(step("cancel-confirn", HashChain.GENESIS))));
        byte[] otherPrevious = HashChain.GENESIS.clone();
        otherPrevious[0] = 1;
        assertFalse(Arrays.equals(original, HashChain.hash(step("cancel-confirm", otherPrevious))));
    }

    @Test
    void emptyAndMissingValuesHashDifferently() {
        Step emptyLabel = new Step("4812", 1, "v:1", Source.BROWSER, Kind.CLICK, "x", "", "visit1", 1, null, null,
                null, AT, AT, HashChain.GENESIS, null);
        Step noLabel = new Step("4812", 1, "v:1", Source.BROWSER, Kind.CLICK, "x", null, "visit1", 1, null, null,
                null, AT, AT, HashChain.GENESIS, null);

        assertFalse(Arrays.equals(HashChain.hash(emptyLabel), HashChain.hash(noLabel)));
    }

    @Test
    void instantsAreTruncatedToStoredPrecision() {
        assertEquals(Instant.parse("2026-11-03T17:55:21.123456Z"),
                HashChain.truncate(Instant.parse("2026-11-03T17:55:21.123456789Z")));
    }
}
