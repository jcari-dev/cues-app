package dev.jcari.cues.ingest;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class SanitizerTest {

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
        "/account/plan                          | /account/plan",
        "/account/plan?email=jo@example.com     | /account/plan",
        "/account/plan#billing                  | /account/plan",
        "/users/jo@example.com/plan             | /users/:email/plan",
        "/users/jo%40example.com                | /users/:email",
        "/orders/4111111111111111               | /orders/:num",
        "/orders/123                            | /orders/123",
        "/files/3f2b8c1e-9a4d-4f6b-8e2a-1c5d7e9f0a1b | /files/:id",
        "//double//slashes/                     | /double/slashes",
        "''                                     | /",
    })
    void pathsKeepOnlySafeSegments(String raw, String expected) {
        assertEquals(expected, Sanitizer.path(raw));
    }

    @Test
    void nullPathBecomesRoot() {
        assertEquals("/", Sanitizer.path(null));
    }

    @Test
    void longPathsAreCut() {
        assertEquals(Sanitizer.MAX_PATH, Sanitizer.path("/" + "a".repeat(500)).length());
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
        "Confirm cancellation                   | Confirm cancellation",
        "'  Pay   now  '                        | Pay now",
        "Email jo@example.com a receipt         | Email [email] a receipt",
        "Card 4111 1111 1111 1111               | Card [number]",
        "Call 555-123-4567                      | Call [number]",
        "Card 4111\u00a01111\u00a01111\u00a01111 | Card [number]",
        "Card 4111/1111_1111/1111               | Card [number]",
        "Call 555\u2011123\u20114567          | Call [number]",
        "Ends 12/31/2026                        | Ends [number]",
        "Pay $14.99                             | Pay $14.99",
        "Step 2 of 3                            | Step 2 of 3",
    })
    void labelsLoseEmailsAndLongNumbers(String raw, String expected) {
        assertEquals(expected, Sanitizer.label(raw));
    }

    @Test
    void labelsLoseControlCharactersAndAreCut() {
        assertEquals("a b c", Sanitizer.label("a\u001fb\u2028c"));
        assertEquals(Sanitizer.MAX_LABEL, Sanitizer.label("x".repeat(300)).length());
        assertNull(Sanitizer.label("   "));
    }

    @Test
    void longLabelsAreCleanedQuickly() {
        assertTimeoutPreemptively(Duration.ofSeconds(1), () -> Sanitizer.label("a".repeat(64_000)));
    }

    @Test
    void namesAreLowercaseTokens() {
        assertTrue(Sanitizer.isName("cancel-confirm"));
        assertTrue(Sanitizer.isName("checkout.v2_step"));
        assertFalse(Sanitizer.isName("Cancel"));
        assertFalse(Sanitizer.isName("has space"));
        assertFalse(Sanitizer.isName("-leading"));
        assertFalse(Sanitizer.isName(null));
    }
}
