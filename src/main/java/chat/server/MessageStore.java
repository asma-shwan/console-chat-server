package chat.server;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** The chat log: saves every message and reads back the latest messages of a room. */
public final class MessageStore {

    private final Database db;

    public MessageStore(Database db) {
        this.db = db;
    }

    /** Saves one message. {@code createdAt} is the time in milliseconds since 1970. */
    public void save(long userId, String room, String content, long createdAt) throws SQLException {
        synchronized (db) { // one thread at a time on the shared connection
            try (PreparedStatement insert = db.connection().prepareStatement(
                    "INSERT INTO messages(user_id, room, content, created_at) VALUES (?, ?, ?, ?)")) {
                insert.setLong(1, userId);
                insert.setString(2, room);
                insert.setString(3, content);
                insert.setLong(4, createdAt);
                insert.executeUpdate();
            }
        }
    }

    /** The newest {@code count} messages of a room, returned oldest first (the order to show them in). */
    public List<StoredMessage> lastMessages(String room, int count) throws SQLException {
        List<StoredMessage> result = new ArrayList<>();
        synchronized (db) { // one thread at a time on the shared connection
            // Newest first with a limit picks the last messages; the join finds the sender's name.
            try (PreparedStatement select = db.connection().prepareStatement(
                    "SELECT m.room, u.username, m.content, m.created_at"
                            + " FROM messages m JOIN users u ON u.id = m.user_id"
                            + " WHERE m.room = ? ORDER BY m.id DESC LIMIT ?")) {
                select.setString(1, room);
                select.setInt(2, count);
                try (ResultSet row = select.executeQuery()) {
                    while (row.next()) {
                        result.add(new StoredMessage(row.getString("room"), row.getString("username"),
                                row.getString("content"), row.getLong("created_at")));
                    }
                }
            }
        }
        Collections.reverse(result); // turn "newest first" into "oldest first"
        return result;
    }
}
