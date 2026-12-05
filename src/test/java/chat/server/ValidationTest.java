package chat.server;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.OptionalInt;
import org.junit.jupiter.api.Test;

class ValidationTest {

    private static String x(int n) {
        return "x".repeat(n);
    }

    @Test
    void usernames() {
        assertTrue(Validation.isUsername("user1"));
        assertTrue(Validation.isUsername("abc"));
        assertTrue(Validation.isUsername(x(16)));
        assertTrue(Validation.isUsername("A_b_9"));
        assertFalse(Validation.isUsername("ab"));
        assertFalse(Validation.isUsername(x(17)));
        assertFalse(Validation.isUsername("user 1"));
        assertFalse(Validation.isUsername("user-1"));
        assertFalse(Validation.isUsername("ئاسما"));
        assertFalse(Validation.isUsername(""));
    }

    @Test
    void passwordsIncludingTheSheetsOwnExample() {
        assertTrue(Validation.isPassword("pass1"));
        assertTrue(Validation.isPassword("abcd"));
        assertTrue(Validation.isPassword(x(64)));
        assertTrue(Validation.isPassword("p@ss'\";--"));
        assertFalse(Validation.isPassword("abc"));
        assertFalse(Validation.isPassword(x(65)));
        assertFalse(Validation.isPassword("my pass"));
        assertFalse(Validation.isPassword("tab\there"));
    }

    @Test
    void roomNames() {
        assertTrue(Validation.isRoomName("room1"));
        assertTrue(Validation.isRoomName("a"));
        assertTrue(Validation.isRoomName("my-room_2"));
        assertTrue(Validation.isRoomName(x(20)));
        assertFalse(Validation.isRoomName(""));
        assertFalse(Validation.isRoomName(x(21)));
        assertFalse(Validation.isRoomName("room 1"));
        assertFalse(Validation.isRoomName("room!"));
    }

    @Test
    void messageText() {
        assertTrue(Validation.isMessageText("Hello all!"));
        assertTrue(Validation.isMessageText(x(500)));
        assertTrue(Validation.isMessageText("سڵاو، چۆنی؟"));
        assertFalse(Validation.isMessageText(""));
        assertFalse(Validation.isMessageText("   "));
        assertFalse(Validation.isMessageText(x(501)));
    }

    @Test
    void historyCount() {
        assertEquals(OptionalInt.of(5), Validation.historyCount("5"));
        assertEquals(OptionalInt.of(1), Validation.historyCount("1"));
        assertEquals(OptionalInt.of(100), Validation.historyCount("100"));
        for (String bad : List.of("0", "101", "-1", "abc", "5.5", "", "5 5")) {
            assertEquals(OptionalInt.empty(), Validation.historyCount(bad), "count: '" + bad + "'");
        }
    }

    @Test
    void maxLineLength() {
        assertEquals(1024, Validation.MAX_LINE_LENGTH);
    }
}
