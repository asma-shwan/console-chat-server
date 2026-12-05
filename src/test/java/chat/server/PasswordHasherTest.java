package chat.server;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Base64;
import org.junit.jupiter.api.Test;

class PasswordHasherTest {

    // 1 000 rounds keeps the tests fast; the real server uses the default of 600 000
    private final PasswordHasher h = new PasswordHasher(1_000);

    @Test
    void rightPasswordMatches() {
        assertTrue(h.verify("pass1", h.hash("pass1")));
    }

    @Test
    void wrongPasswordFails() {
        assertFalse(h.verify("pass2", h.hash("pass1")));
    }

    @Test
    void samePasswordHashesDifferently() {
        assertNotEquals(h.hash("pass1"), h.hash("pass1"));
    }

    @Test
    void hashDoesNotContainThePassword() {
        assertFalse(h.hash("s3cretPw").contains("s3cretPw"));
    }

    @Test
    void storedFormat() {
        String[] parts = h.hash("pass1").split("\\$");
        assertEquals(4, parts.length);
        assertEquals("pbkdf2-sha256", parts[0]);
        assertEquals("1000", parts[1]);
        assertEquals(16, Base64.getDecoder().decode(parts[2]).length); // salt
        assertEquals(32, Base64.getDecoder().decode(parts[3]).length); // 256-bit hash
    }

    @Test
    void iterationCountComesFromTheStoredValue() {
        String madeWithTwoThousand = new PasswordHasher(2_000).hash("pass1");
        assertTrue(new PasswordHasher(1_000).verify("pass1", madeWithTwoThousand));
    }

    @Test
    void malformedStoredValueIsJustFalse() {
        for (String bad : new String[] {null, "", "pass1", "pbkdf2-sha256$x$y$z", "a$b$c"}) {
            assertFalse(h.verify("pass1", bad), "stored: " + bad);
        }
    }

    @Test
    void defaultIsSixHundredThousand() {
        assertEquals(600_000, PasswordHasher.DEFAULT_ITERATIONS);
    }
}
