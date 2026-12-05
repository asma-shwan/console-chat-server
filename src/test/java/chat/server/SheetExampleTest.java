package chat.server;

import static chat.server.Lines.live;
import static chat.server.Lines.old;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

/** The "Protocol Example" from the assignment sheet, typed exactly as the teacher wrote it. */
@Timeout(30)
class SheetExampleTest extends ServerTestBase {

    @Test
    void theSixLinesFromTheSheetWorkExactlyAsWritten() {
        TestClient c = connect();
        c.send("REGISTER user1 pass1");
        c.expect("OK Registered user1. Now log in.");
        c.send("LOGIN user1 pass1");
        c.expect("OK Logged in as user1");
        c.send("JOIN room1");
        c.expect("OK Joined room1");
        c.send("MSG room1 Hello all!");
        c.expectMatch(live("room1", "user1", "Hello all!"));
        c.send("HISTORY room1 5");
        c.expect("--- room1: last 1 messages ---");
        c.expectMatch(old("room1", "user1", "Hello all!"));
        c.expect("--- end ---");
        c.send("QUIT");
        c.expect("OK Bye");
        assertNull(c.read());
    }
}
