package chat.server;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;

class RoomsTest {

    /** A stand-in for a connected client: it just remembers the lines it was sent. */
    private static final class Listener implements Recipient {
        final List<String> lines = Collections.synchronizedList(new ArrayList<>());

        @Override
        public void send(String line) {
            lines.add(line);
        }
    }

    private final Rooms rooms = new Rooms();
    private final Listener a = new Listener();
    private final Listener b = new Listener();
    private final Listener c = new Listener();

    @Test
    void joinTwiceIsFalseTheSecondTime() {
        assertTrue(rooms.join("room1", a, "a joined"));
        assertFalse(rooms.join("room1", a, "a joined"));
    }

    @Test
    void joiningTellsThoseAlreadyThereButNotTheJoiner() {
        rooms.join("room1", a, "a joined");
        rooms.join("room1", b, "b joined");
        assertEquals(List.of("b joined"), a.lines);
        assertEquals(List.of(), b.lines);
    }

    @Test
    void joiningARoomYouAreAlreadyInTellsNobody() {
        rooms.join("room1", a, "a joined");
        rooms.join("room1", b, "b joined");
        rooms.join("room1", b, "b joined");
        assertEquals(List.of("b joined"), a.lines);
    }

    @Test
    void joiningTellsOnlyThatRoom() {
        rooms.join("room1", a, "a joined");
        rooms.join("room2", b, "b joined");
        assertEquals(List.of(), a.lines);
    }

    @Test
    void sendReachesMembersOnly() {
        rooms.join("room1", a, "");
        rooms.join("room1", b, "");
        rooms.join("room2", c, "");
        a.lines.clear(); // forget the join notice
        rooms.send("room1", "hi");
        assertEquals(List.of("hi"), a.lines);
        assertEquals(List.of("hi"), b.lines);
        assertEquals(List.of(), c.lines);
    }

    @Test
    void isMemberKnowsWhoIsWhere() {
        rooms.join("room1", a, "");
        assertTrue(rooms.isMember("room1", a));
        assertFalse(rooms.isMember("room1", b));
        assertFalse(rooms.isMember("room2", a));
    }

    @Test
    void leaveAllReturnsTheRoomsSortedAndStopsDelivery() {
        rooms.join("zebra", a, "");
        rooms.join("apple", a, "");
        assertEquals(List.of("apple", "zebra"), rooms.leaveAll(a));
        rooms.send("apple", "hi");
        assertEquals(List.of(), a.lines);
        assertFalse(rooms.isMember("apple", a));
        assertEquals(List.of(), rooms.leaveAll(a));
    }

    @Test
    void leavingDoesNotRemoveTheOthers() {
        rooms.join("room1", a, "");
        rooms.join("room1", b, "");
        rooms.leaveAll(a);
        rooms.send("room1", "hi");
        assertEquals(List.of("hi"), b.lines);
    }

    @Test
    void sendingToAnUnknownRoomDoesNothing() {
        rooms.send("nowhere", "hi");
    }

    @Test
    void joiningAndSendingAtTheSameTimeIsSafe() throws InterruptedException {
        AtomicReference<Throwable> failure = new AtomicReference<>();
        List<Thread> threads = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            Listener member = new Listener();
            threads.add(new Thread(() -> {
                for (int n = 0; n < 500; n++) {
                    rooms.join("room1", member, "joined");
                    rooms.leaveAll(member);
                }
            }));
            threads.add(new Thread(() -> {
                for (int n = 0; n < 500; n++) {
                    rooms.send("room1", "line " + n);
                }
            }));
        }
        for (Thread t : threads) {
            t.setUncaughtExceptionHandler((thread, error) -> failure.set(error));
            t.start();
        }
        for (Thread t : threads) {
            t.join();
        }
        assertNull(failure.get());
    }
}
