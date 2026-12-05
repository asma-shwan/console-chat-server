package chat.server;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;

/**
 * The SQLite database file, opened through JDBC.
 *
 * The whole server shares this one connection. Many client threads use it, so every piece of
 * code that touches the connection must do it inside {@code synchronized (database) { ... }}.
 * That way only one thread talks to the database at a time.
 */
public final class Database implements AutoCloseable {

    // The two tables exactly as the assignment gives them.
    // "IF NOT EXISTS" is added so the server can be started a second time on the same file.
    private static final String CREATE_USERS =
            "CREATE TABLE IF NOT EXISTS users(id INTEGER PRIMARY KEY AUTOINCREMENT, username TEXT, password TEXT)";
    private static final String CREATE_MESSAGES =
            "CREATE TABLE IF NOT EXISTS messages(id INTEGER PRIMARY KEY AUTOINCREMENT, user_id INTEGER, room TEXT,"
                    + " content TEXT, created_at INTEGER)";

    private final Connection connection;

    /** Opens the file (SQLite creates it when it does not exist yet) and makes sure both tables are there. */
    public Database(String file) throws SQLException {
        connection = DriverManager.getConnection("jdbc:sqlite:" + file);
        try (Statement statement = connection.createStatement()) {
            statement.execute(CREATE_USERS);
            statement.execute(CREATE_MESSAGES);
        } catch (SQLException e) {
            connection.close();
            throw e;
        }
    }

    /** The shared connection. Use it only inside {@code synchronized (database)}. */
    public Connection connection() {
        return connection;
    }

    /**
     * Closes the file. Calling it a second time does nothing.
     * It is synchronized like every other use of the connection, so it waits for a query that is still running.
     */
    @Override
    public synchronized void close() {
        try {
            connection.close();
        } catch (SQLException e) {
            // the server is stopping anyway; there is nothing useful left to do
        }
    }
}
