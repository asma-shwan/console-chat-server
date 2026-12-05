package chat.server;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.nio.file.Path;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class DatabaseTest {

    @TempDir
    Path tempDir;

    private String file() {
        return tempDir.resolve("chat.db").toString();
    }

    private static List<String> columns(Database db, String table) throws SQLException {
        return TestSql.rows(db, "PRAGMA table_info(" + table + ")", "name", "type");
    }

    @Test
    void tablesAreExactlyTheSheets() throws SQLException {
        try (Database db = new Database(file())) {
            assertEquals(List.of("id INTEGER", "username TEXT", "password TEXT"), columns(db, "users"));
            assertEquals(
                    List.of("id INTEGER", "user_id INTEGER", "room TEXT", "content TEXT", "created_at INTEGER"),
                    columns(db, "messages"));
            // nothing else was created: no extra table, no index
            List<String> names = TestSql.rows(db,
                    "SELECT name FROM sqlite_master WHERE type IN ('table','index') AND name NOT LIKE 'sqlite_%'",
                    "name");
            assertEquals(Set.of("users", "messages"), new HashSet<>(names));
            assertEquals(2, names.size());
        }
    }

    @Test
    void openingTwiceKeepsTheData() throws SQLException {
        try (Database db = new Database(file())) {
            synchronized (db) {
                try (PreparedStatement ps = db.connection()
                        .prepareStatement("INSERT INTO users(username, password) VALUES (?, ?)")) {
                    ps.setString(1, "user1");
                    ps.setString(2, "some-hash");
                    ps.executeUpdate();
                }
            }
        }
        try (Database db = new Database(file())) {
            assertEquals(1, TestSql.count(db, "SELECT COUNT(*) FROM users WHERE username = 'user1'"));
        }
    }

    @Test
    void closingTwiceIsSafe() throws SQLException {
        Database db = new Database(file());
        db.close();
        db.close();
    }
}
