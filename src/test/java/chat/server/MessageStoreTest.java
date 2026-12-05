package chat.server;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.nio.file.Path;
import java.sql.SQLException;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class MessageStoreTest {

    @TempDir
    Path tempDir;

    private Database db;
    private MessageStore messages;
    private long id1;
    private long id2;

    @BeforeEach
    void open() throws SQLException {
        db = new Database(tempDir.resolve("chat.db").toString());
        AccountService accounts = new AccountService(db, new PasswordHasher(1_000));
        accounts.register("user1", "pass1");
        accounts.register("user2", "pass2");
        id1 = accounts.login("user1", "pass1").getAsLong();
        id2 = accounts.login("user2", "pass2").getAsLong();
        messages = new MessageStore(db);
    }

    @AfterEach
    void close() {
        db.close();
    }

    private static List<String> contents(List<StoredMessage> list) {
        return list.stream().map(StoredMessage::content).toList();
    }

    @Test
    void savesAndReadsBack() throws SQLException {
        messages.save(id1, "room1", "Hello all!", 1000L);
        assertEquals(List.of(new StoredMessage("room1", "user1", "Hello all!", 1000L)),
                messages.lastMessages("room1", 5));
    }

    @Test
    void returnsTheNewestCountOldestFirst() throws SQLException {
        for (int i = 1; i <= 7; i++) {
            messages.save(id1, "room1", "m" + i, i);
        }
        assertEquals(List.of("m3", "m4", "m5", "m6", "m7"), contents(messages.lastMessages("room1", 5)));
    }

    @Test
    void roomsAreSeparate() throws SQLException {
        messages.save(id1, "room1", "in one", 1L);
        messages.save(id1, "room2", "in two", 2L);
        assertEquals(List.of("in one"), contents(messages.lastMessages("room1", 5)));
        assertEquals(List.of("in two"), contents(messages.lastMessages("room2", 5)));
    }

    @Test
    void namesTheRightSender() throws SQLException {
        messages.save(id1, "room1", "from one", 1L);
        messages.save(id2, "room1", "from two", 2L);
        List<StoredMessage> list = messages.lastMessages("room1", 5);
        assertEquals("user1", list.get(0).username());
        assertEquals("user2", list.get(1).username());
    }

    @Test
    void unusedRoomIsEmpty() throws SQLException {
        assertEquals(List.of(), messages.lastMessages("nowhere", 5));
    }

    @Test
    void kurdishTextComesBackUnchanged() throws SQLException {
        messages.save(id1, "room1", "سڵاو، چۆنی؟", 1L);
        assertEquals("سڵاو، چۆنی؟", messages.lastMessages("room1", 1).get(0).content());
    }

    @Test
    void sqlInAMessageIsJustText() throws SQLException {
        String evil = "'); DROP TABLE messages;--";
        messages.save(id1, "room1", evil, 1L);
        assertEquals(evil, messages.lastMessages("room1", 1).get(0).content());
        assertEquals(1, TestSql.count(db, "SELECT COUNT(*) FROM messages"));
    }

    @Test
    void theRowHoldsTheSendersIdRoomTextAndTime() throws SQLException {
        messages.save(id2, "room1", "Hello all!", 1796479530000L);
        assertEquals(List.of(id2 + " room1 Hello all! 1796479530000"),
                TestSql.rows(db, "SELECT * FROM messages", "user_id", "room", "content", "created_at"));
    }
}
