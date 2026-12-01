package dev.jcari.cues.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class CuesPropertiesTest {

    private static final String SECRET = "test-signing-secret-test-signing-secret";
    private static final String KEY = "test-server-key-test-server-key";

    private static CuesProperties withReps(String... reps) {
        return new CuesProperties(SECRET, KEY, List.of(" https://App.Example.com/ "), 90, false,
                new CuesProperties.Admin("admin", "admin-password-123"), List.of(reps));
    }

    @Test
    void readsOneSignInPerRep() {
        CuesProperties properties = withReps("alice:alice-password-1", " bob:{bcrypt}$2a$10$abc ", "");

        assertEquals(Map.of("alice", "alice-password-1", "bob", "{bcrypt}$2a$10$abc"), properties.repLogins());
        assertTrue(CuesProperties.isHashed("{bcrypt}$2a$10$abc"));
        assertFalse(CuesProperties.isHashed("alice-password-1"));
    }

    @Test
    void refusesWeakDuplicateOrMalformedReps() {
        assertThrows(IllegalStateException.class, () -> withReps("alice:short"));
        assertThrows(IllegalStateException.class, () -> withReps("alice"));
        assertThrows(IllegalStateException.class, () -> withReps("Alice Smith:alice-password-1"));
        assertThrows(IllegalStateException.class, () -> withReps("alice:alice-password-1", "alice:other-password-1"));
        assertThrows(IllegalStateException.class, () -> withReps("admin:admin-password-456"));
        assertThrows(IllegalStateException.class, () -> withReps("ana-100001:ana-password-01", "ana-100002:ana-password-02"));
    }

    @Test
    void normalizesAllowedOrigins() {
        CuesProperties properties = withReps();

        assertTrue(properties.allowsOrigin("https://app.example.com"));
        assertFalse(properties.allowsOrigin("https://other.example.com"));
        assertFalse(properties.allowsOrigin(null));
    }
}
