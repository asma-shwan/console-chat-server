package chat.server;

import java.nio.file.Path;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.io.TempDir;

/**
 * Starts a real server before every test and stops it afterwards.
 * Each test gets its own empty database file and a free port picked by the operating system.
 */
public abstract class ServerTestBase {

    @TempDir
    protected Path tempDir;

    protected Path dbFile;
    protected Database db;
    protected AccountService accounts;
    protected MessageStore messages;
    protected ChatServer server;

    private final List<TestClient> clients = new ArrayList<>();

    @BeforeEach
    protected void startServer() throws Exception {
        dbFile = tempDir.resolve("chat.db");
        openDatabaseAndStart();
    }

    @AfterEach
    protected void stopServer() {
        for (TestClient client : clients) {
            client.close();
        }
        server.close();
        db.close();
    }

    private void openDatabaseAndStart() throws Exception {
        db = new Database(dbFile.toString());
        accounts = new AccountService(db, new PasswordHasher(1_000)); // few rounds: keeps the tests fast
        messages = new MessageStore(db);
        server = new ChatServer(0, accounts, messages); // port 0 = any free port
        server.start();
    }

    /** A new connection to the server. It is closed automatically after the test. */
    protected TestClient connect() {
        TestClient client = new TestClient(server.port());
        clients.add(client);
        return client;
    }

    /** Stops the server and the database, then starts both again on the same database file. */
    protected void restartServer() throws Exception {
        server.close();
        db.close();
        openDatabaseAndStart();
    }

    /** The single number a query returns. */
    protected long count(String sql) throws SQLException {
        return TestSql.count(db, sql);
    }
}
