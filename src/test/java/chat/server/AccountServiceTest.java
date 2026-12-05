package chat.server;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class AccountServiceTest {

    @TempDir
    Path tempDir;

    private Database db;
    private AccountService accounts;

    @BeforeEach
    void open() throws SQLException {
        db = new Database(tempDir.resolve("chat.db").toString());
        accounts = new AccountService(db, new PasswordHasher(1_000));
    }

    @AfterEach
    void close() {
        db.close();
    }

    @Test
    void registerThenLogin() throws SQLException {
        assertTrue(accounts.register("user1", "pass1"));
        assertTrue(accounts.login("user1", "pass1").isPresent());
    }

    @Test
    void loginGivesTheUsersId() throws SQLException {
        accounts.register("user1", "pass1");
        accounts.register("user2", "pass2");
        long id2 = TestSql.count(db, "SELECT id FROM users WHERE username = 'user2'");
        assertEquals(id2, accounts.login("user2", "pass2").getAsLong());
    }

    @Test
    void takenNameIsRefused() throws SQLException {
        assertTrue(accounts.register("user1", "pass1"));
        assertFalse(accounts.register("user1", "other"));
        assertEquals(1, TestSql.count(db, "SELECT COUNT(*) FROM users"));
    }

    @Test
    void wrongPasswordAndUnknownUserAreEmpty() throws SQLException {
        accounts.register("user1", "pass1");
        assertTrue(accounts.login("user1", "wrong").isEmpty());
        assertTrue(accounts.login("nobody", "pass1").isEmpty());
    }

    @Test
    void passwordColumnHoldsAHashNotThePassword() throws SQLException {
        accounts.register("user1", "pass1");
        String stored = TestSql.text(db, "SELECT password FROM users WHERE username = 'user1'");
        assertNotEquals("pass1", stored);
        assertTrue(stored.startsWith("pbkdf2-sha256$"), stored);
    }

    @Test
    void caseMatters() throws SQLException {
        assertTrue(accounts.register("Asma", "pass1"));
        assertTrue(accounts.register("asma", "pass1"));
        assertTrue(accounts.login("ASMA", "pass1").isEmpty());
    }

    @Test
    void quotesInAPasswordAreJustText() throws SQLException {
        assertTrue(accounts.register("user1", "x';--\""));
        assertTrue(accounts.login("user1", "x';--\"").isPresent());
        assertTrue(accounts.login("user1", "x").isEmpty());
    }

    @Test
    void sameNameAtTheSameInstantSucceedsOnce() throws Exception {
        int threads = 20;
        CountDownLatch start = new CountDownLatch(1);
        AtomicInteger successes = new AtomicInteger();
        List<Thread> workers = new ArrayList<>();
        for (int i = 0; i < threads; i++) {
            Thread t = new Thread(() -> {
                try {
                    start.await();
                    if (accounts.register("user1", "pass1")) {
                        successes.incrementAndGet();
                    }
                } catch (Exception e) {
                    throw new RuntimeException(e);
                }
            });
            workers.add(t);
            t.start();
        }
        start.countDown(); // release all 20 at once
        for (Thread t : workers) {
            t.join();
        }
        assertEquals(1, successes.get());
        assertEquals(1, TestSql.count(db, "SELECT COUNT(*) FROM users WHERE username = 'user1'"));
    }

    @Test
    void loginSurvivesReopeningTheFile() throws SQLException {
        accounts.register("user1", "pass1");
        db.close();
        db = new Database(tempDir.resolve("chat.db").toString());
        accounts = new AccountService(db, new PasswordHasher(1_000));
        assertTrue(accounts.login("user1", "pass1").isPresent());
    }
}
