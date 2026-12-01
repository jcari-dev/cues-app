package dev.jcari.cues.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import dev.jcari.cues.client.CuesToken.InvalidTokenException;
import dev.jcari.cues.client.CuesToken.Reason;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Base64;
import org.junit.jupiter.api.Test;

class CuesTokenTest {

    private static final String SECRET = "0123456789abcdef0123456789abcdef";
    private static final Instant NOW = Instant.parse("2026-11-03T17:55:00Z");

    private final CuesToken tokens = new CuesToken(SECRET);

    @Test
    void signedTokenVerifiesToTheSameAccount() {
        String token = tokens.sign("4812", NOW.plusSeconds(3600));

        CuesToken.Claims claims = tokens.verify(token, NOW);

        assertEquals("4812", claims.account());
        assertEquals(NOW.plusSeconds(3600), claims.expiresAt());
    }

    /** The worked example in docs/protocol.md, which the Node, Python and PHP snippets there reproduce. */
    @Test
    void matchesTheDocumentedExample() {
        String token = new CuesToken("test-signing-secret-test-signing-secret").sign("demo-4812", Instant.ofEpochSecond(1800000000L));

        assertEquals("v1.ZGVtby00ODEyCjE4MDAwMDAwMDA.TPiGlcGilTfcRmmGCma6Eio-3Z7-OPqlMSIWCrUynRA", token);
    }

    @Test
    void expiredTokenIsRejected() {
        String token = tokens.sign("4812", NOW.plusSeconds(60));

        assertReason(Reason.EXPIRED, () -> tokens.verify(token, NOW.plusSeconds(60)));
    }

    @Test
    void tokenFromAnotherSecretIsRejected() {
        String token = new CuesToken("another-secret-another-secret-123").sign("4812", NOW.plusSeconds(60));

        assertReason(Reason.BAD_SIGNATURE, () -> tokens.verify(token, NOW));
    }

    @Test
    void swappingTheAccountBreaksTheSignature() {
        String[] parts = tokens.sign("4812", NOW.plusSeconds(60)).split("\\.");
        String forged = Base64.getUrlEncoder().withoutPadding()
                .encodeToString(("9999\n" + NOW.plusSeconds(60).getEpochSecond()).getBytes(StandardCharsets.UTF_8));

        assertReason(Reason.BAD_SIGNATURE, () -> tokens.verify(parts[0] + "." + forged + "." + parts[2], NOW));
    }

    @Test
    void malformedTokensAreRejected() {
        for (String token : new String[] {null, "", "v1", "v1.a", "v2.a.b", "v1.%%%.b", "v1.a.b.c"}) {
            assertReason(Reason.MALFORMED, () -> tokens.verify(token, NOW));
        }
    }

    @Test
    void shortSecretsAreRefused() {
        assertThrows(IllegalArgumentException.class, () -> new CuesToken("too-short"));
    }

    @Test
    void invalidAccountIdsAreRefused() {
        assertThrows(IllegalArgumentException.class, () -> tokens.sign("has space", NOW));
        assertThrows(IllegalArgumentException.class, () -> tokens.sign("x".repeat(65), NOW));
    }

    private static void assertReason(Reason expected, Runnable action) {
        InvalidTokenException e = assertThrows(InvalidTokenException.class, action::run);
        assertEquals(expected, e.reason());
    }
}
