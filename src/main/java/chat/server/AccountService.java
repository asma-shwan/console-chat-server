package chat.server;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.OptionalLong;

/** User accounts: creating one (register) and checking a username and password (login). */
public final class AccountService {

    private final Database db;
    private final PasswordHasher hasher;

    public AccountService(Database db, PasswordHasher hasher) {
        this.db = db;
        this.hasher = hasher;
    }

    /**
     * Creates an account. Returns false when the username is already taken.
     * The password itself is never stored, only its hash.
     */
    public boolean register(String username, String password) throws SQLException {
        // Hashing is slow on purpose, so it is done before taking the database lock.
        String hash = hasher.hash(password);

        // "Is the name free?" and "insert it" must happen as one step. The users table has no
        // unique rule, so this lock is what stops two people getting the same name at the same moment.
        synchronized (db) {
            if (usernameExists(username)) {
                return false;
            }
            try (PreparedStatement insert = db.connection()
                    .prepareStatement("INSERT INTO users(username, password) VALUES (?, ?)")) {
                insert.setString(1, username);
                insert.setString(2, hash);
                insert.executeUpdate();
            }
            return true;
        }
    }

    /** Returns the user's id when the username exists and the password is right; otherwise empty. */
    public OptionalLong login(String username, String password) throws SQLException {
        long id;
        String storedHash;
        synchronized (db) { // one thread at a time on the shared connection
            try (PreparedStatement select = db.connection()
                    .prepareStatement("SELECT id, password FROM users WHERE username = ?")) {
                select.setString(1, username);
                try (ResultSet row = select.executeQuery()) {
                    if (!row.next()) {
                        return OptionalLong.empty(); // no such user
                    }
                    id = row.getLong("id");
                    storedHash = row.getString("password");
                }
            }
        }
        // Checking the password is slow on purpose, so it is done after the lock is released.
        return hasher.verify(password, storedHash) ? OptionalLong.of(id) : OptionalLong.empty();
    }

    // Call only while holding the database lock.
    private boolean usernameExists(String username) throws SQLException {
        try (PreparedStatement select = db.connection()
                .prepareStatement("SELECT 1 FROM users WHERE username = ?")) {
            select.setString(1, username);
            try (ResultSet row = select.executeQuery()) {
                return row.next();
            }
        }
    }
}
