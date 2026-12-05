package chat.server;

import static chat.server.Lines.live;
import static chat.server.Lines.old;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.SQLException;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

@Timeout(30)
class RoomsOverSocketTest extends ServerTestBase {

    private TestClient a; // user1
    private TestClient b; // user2
    private TestClient d; // user3

    @BeforeEach
    void threeUsersLoggedIn() {
        a = connect();
        a.loginAs("user1");
        b = connect();
        b.loginAs("user2");
        d = connect();
        d.loginAs("user3");
    }

    private static void join(TestClient client, String room) {
        client.send("JOIN " + room);
        client.expect("OK Joined " + room);
    }

    /** user1 and user2 are both in room1, and user1 has already read the "user2 joined" notice. */
    private void aAndBInRoom1() {
        join(a, "room1");
        join(b, "room1");
        a.expect("* user2 joined room1");
    }

    @Test
    void joinTwice() {
        join(a, "room1");
        a.send("JOIN room1");
        a.expect("OK Already in room1");
    }

    @Test
    void badRoomNameAndUsage() {
        a.send("JOIN room!");
        a.expect("ERR Room name must be 1 to 20 letters, digits, underscore or dash");
        a.send("JOIN");
        a.expect("ERR Usage: JOIN <room>");
        a.send("JOIN a b");
        a.expect("ERR Room name must be 1 to 20 letters, digits, underscore or dash");
    }

    @Test
    void othersSeeTheJoinNotice() {
        join(a, "room1");
        join(b, "room1");
        a.expect("* user2 joined room1");
    }

    @Test
    void aJoinNoticeGoesOnlyToThoseWhoWereAlreadyInTheRoom() {
        // The mistake this guards against depends on thread timing: user2 joins right after user1
        // and must never be told that user1 joined. To make bad timing likely, the scenario is
        // repeated (for at most three seconds) while extra threads keep every processor busy.
        AtomicBoolean stop = new AtomicBoolean();
        for (int i = 0; i < 2 * Runtime.getRuntime().availableProcessors(); i++) {
            Thread busy = new Thread(() -> {
                while (!stop.get()) {
                    Thread.onSpinWait();
                }
            });
            busy.setDaemon(true);
            busy.start();
        }
        long deadline = System.currentTimeMillis() + 3_000;
        try {
            for (int i = 0; i < 300 && System.currentTimeMillis() < deadline; i++) {
                String room = "r" + i;
                join(a, room);
                join(b, room); // user2's first line about this room must be its own "OK Joined"
                a.expect("* user2 joined " + room);
            }
        } finally {
            stop.set(true);
        }
    }

    @Test
    void everyoneInTheRoomGetsTheMessageIncludingTheSender() {
        aAndBInRoom1();
        a.send("MSG room1 Hello all!");
        a.expectMatch(live("room1", "user1", "Hello all!"));
        b.expectMatch(live("room1", "user1", "Hello all!"));
    }

    @Test
    void peopleInOtherRoomsGetNothing() {
        join(a, "room1");
        join(d, "room2");
        a.send("MSG room1 secret");
        a.read();
        d.send("MSG room2 mine");
        d.expectMatch(live("room2", "user3", "mine")); // d's next line is its own message, not a's
    }

    @Test
    void msgAndHistoryNeedJoin() {
        a.send("MSG room1 hi");
        a.expect("ERR Join room1 first");
        a.send("HISTORY room1 5");
        a.expect("ERR Join room1 first");
    }

    @Test
    void oneConnectionInTwoRooms() {
        join(a, "room1");
        join(a, "room2");
        join(b, "room1");
        a.expect("* user2 joined room1");
        join(d, "room2");
        a.expect("* user3 joined room2");
        b.send("MSG room1 one");
        a.expectMatch(live("room1", "user2", "one"));
        d.send("MSG room2 two");
        a.expectMatch(live("room2", "user3", "two"));
    }

    @Test
    void msgUsageAndLength() {
        join(a, "room1");
        a.send("MSG room1");
        a.expect("ERR Usage: MSG <room> <text>");
        a.send("MSG");
        a.expect("ERR Usage: MSG <room> <text>");
        a.send("MSG room1 " + "x".repeat(501));
        a.expect("ERR Message must be 1 to 500 characters");
        a.send("MSG room1 " + "x".repeat(500));
        a.expectMatch(live("room1", "user1", "x".repeat(500)));
    }

    @Test
    void badRoomNameInMsgAndHistory() {
        a.send("MSG room! hi");
        a.expect("ERR Room name must be 1 to 20 letters, digits, underscore or dash");
        a.send("HISTORY room! 5");
        a.expect("ERR Room name must be 1 to 20 letters, digits, underscore or dash");
    }

    @Test
    void theTextKeepsItsInnerSpaces() {
        join(a, "room1");
        a.send("MSG room1   two  spaces  ");
        a.expectMatch(live("room1", "user1", "two  spaces"));
    }

    @Test
    void historyGivesTheNewestCountOldestFirst() {
        join(a, "room1");
        for (int i = 1; i <= 7; i++) {
            a.send("MSG room1 m" + i);
            a.read();
        }
        a.send("HISTORY room1 5");
        a.expect("--- room1: last 5 messages ---");
        for (int i = 3; i <= 7; i++) {
            a.expectMatch(old("room1", "user1", "m" + i));
        }
        a.expect("--- end ---");
    }

    @Test
    void historyWithoutACountMeansTen() {
        join(a, "room1");
        for (int i = 1; i <= 12; i++) {
            a.send("MSG room1 m" + i);
            a.read();
        }
        a.send("HISTORY room1");
        a.expect("--- room1: last 10 messages ---");
        for (int i = 3; i <= 12; i++) {
            a.expectMatch(old("room1", "user1", "m" + i));
        }
        a.expect("--- end ---");
    }

    @Test
    void badHistoryCountAndUsage() {
        join(a, "room1");
        for (String bad : List.of("0", "101", "abc", "-1")) {
            a.send("HISTORY room1 " + bad);
            a.expect("ERR Count must be a number from 1 to 100");
        }
        a.send("HISTORY");
        a.expect("ERR Usage: HISTORY <room> [count]");
        a.send("HISTORY room1 5 6");
        a.expect("ERR Count must be a number from 1 to 100");
    }

    @Test
    void historyOfAQuietRoomIsAnEmptyBlock() {
        join(a, "room1");
        a.send("HISTORY room1 5");
        a.expect("--- room1: last 0 messages ---");
        a.expect("--- end ---");
    }

    @Test
    void historyIsSeenByALaterJoiner() {
        join(a, "room1");
        a.send("MSG room1 early");
        a.read();
        join(b, "room1");
        b.send("HISTORY room1 5");
        b.expect("--- room1: last 1 messages ---");
        b.expectMatch(old("room1", "user1", "early"));
        b.expect("--- end ---");
    }

    @Test
    void kurdishTextLiveAndInHistory() {
        join(a, "room1");
        a.send("MSG room1 سڵاو، چۆنی؟");
        a.expectMatch(live("room1", "user1", "سڵاو، چۆنی؟"));
        a.send("HISTORY room1 1");
        a.read();
        a.expectMatch(old("room1", "user1", "سڵاو، چۆنی؟"));
    }

    @Test
    void sqlInAMessageIsJustText() {
        join(a, "room1");
        a.send("MSG room1 '); DROP TABLE messages;--");
        a.expectMatch(live("room1", "user1", "'); DROP TABLE messages;--"));
        a.send("MSG room1 still here");
        a.expectMatch(live("room1", "user1", "still here"));
    }

    @Test
    void theRowHasTheSendersIdAndTheTimeInMilliseconds() throws SQLException {
        join(a, "room1");
        long before = System.currentTimeMillis();
        a.send("MSG room1 Hello all!");
        a.read();
        long after = System.currentTimeMillis();
        assertEquals(count("SELECT id FROM users WHERE username = 'user1'"), count("SELECT user_id FROM messages"));
        long createdAt = count("SELECT created_at FROM messages");
        assertTrue(before <= createdAt && createdAt <= after, "created_at " + createdAt);
    }

    @Test
    void quitGivesALeaveNotice() {
        aAndBInRoom1();
        b.send("QUIT");
        a.expect("* user2 left room1");
    }

    @Test
    void aSuddenDisconnectGivesALeaveNoticeAndTheRoomKeepsWorking() {
        aAndBInRoom1();
        b.close(); // no QUIT
        a.expect("* user2 left room1");
        a.send("MSG room1 still works");
        a.expectMatch(live("room1", "user1", "still works"));
    }

    @Test
    void aHistoryBlockIsNeverInterrupted() throws InterruptedException {
        aAndBInRoom1();
        for (int i = 1; i <= 20; i++) {
            b.send("MSG room1 before-" + i);
            b.read();
            a.read();
        }
        // user2 floods the room from another thread while user1 keeps asking for history
        Thread flood = new Thread(() -> {
            for (int i = 1; i <= 200; i++) {
                b.send("MSG room1 flood-" + i);
            }
        });
        flood.start();
        String anyOldLine = "\\[room1\\] \\d{4}-\\d\\d-\\d\\d \\d\\d:\\d\\d user2: .*";
        String anyLiveLine = "\\[room1\\] \\d\\d:\\d\\d user2: .*";
        for (int round = 0; round < 30; round++) {
            a.send("HISTORY room1 20");
            String line = a.read();
            while (!line.startsWith("--- room1: last 20 messages ---")) {
                assertTrue(line.matches(anyLiveLine), "outside a block: " + line);
                line = a.read();
            }
            for (int i = 0; i < 20; i++) {
                line = a.read();
                assertTrue(line.matches(anyOldLine), "inside a block: " + line);
                assertFalse(line.matches(anyLiveLine));
            }
            a.expect("--- end ---");
        }
        flood.join();
    }

    @Test
    void closingTheServerWithPeopleInARoomShowsOnlyTheShutdownLine() {
        join(a, "room1");
        join(b, "room1");
        a.expect("* user2 joined room1");
        join(d, "room1");
        a.expect("* user3 joined room1");
        b.expect("* user3 joined room1");

        server.close();

        for (TestClient client : List.of(a, b, d)) {
            client.expect("* Server is shutting down");
            assertNull(client.read()); // nothing else, such as "user2 left room1", before the connection ends
        }
    }

    @Test
    @Timeout(60)
    void closingTheServerDoesNotHangWhenAClientHasStoppedReading() throws InterruptedException {
        join(a, "room1");
        for (int i = 0; i < 100; i++) {
            a.send("MSG room1 " + "x".repeat(500));
            a.read();
        }
        // user1 now asks for far more history than a connection can hold, and never reads it.
        // The server's thread for user1 ends up stuck in the middle of sending.
        for (int i = 0; i < 400; i++) {
            a.send("HISTORY room1 100");
        }
        Thread.sleep(1_500); // give the server time to fill the connection

        assertTimeoutPreemptively(Duration.ofSeconds(15), () -> server.close());
    }
}
