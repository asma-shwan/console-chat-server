package chat.server;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.PrintStream;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

@Timeout(30)
class AccountsOverSocketTest extends ServerTestBase {

    private TestClient c;

    @BeforeEach
    void connectOneClient() {
        c = connect();
    }

    @Test
    void welcomeIsTheFirstLine() throws IOException {
        try (Socket socket = new Socket("127.0.0.1", server.port())) {
            socket.setSoTimeout(5_000);
            BufferedReader in = new BufferedReader(
                    new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
            assertEquals("OK Welcome. Commands: REGISTER LOGIN JOIN MSG HISTORY QUIT", in.readLine());
        }
    }

    @Test
    void registerLoginQuit() {
        c.send("REGISTER user1 pass1");
        c.expect("OK Registered user1. Now log in.");
        c.send("LOGIN user1 pass1");
        c.expect("OK Logged in as user1");
        c.send("QUIT");
        c.expect("OK Bye");
        assertNull(c.read()); // the server closed the connection
    }

    @Test
    void registeringDoesNotLogIn() {
        c.send("REGISTER user1 pass1");
        c.read();
        c.send("JOIN room1");
        c.expect("ERR Log in first");
    }

    @Test
    void takenName() {
        c.send("REGISTER user1 pass1");
        c.read();
        c.send("REGISTER user1 other");
        c.expect("ERR Username already taken");
    }

    @Test
    void badUsername() {
        c.send("REGISTER ab pass1");
        c.expect("ERR Username must be 3 to 16 letters, digits or underscore");
    }

    @Test
    void badPassword() {
        c.send("REGISTER user1 abc");
        c.expect("ERR Password must be 4 to 64 characters without spaces");
    }

    @Test
    void passwordWithASpaceIsRefused() {
        c.send("REGISTER user1 my pass");
        c.expect("ERR Password must be 4 to 64 characters without spaces");
    }

    @Test
    void usage() {
        c.send("REGISTER user1");
        c.expect("ERR Usage: REGISTER <username> <password>");
        c.send("REGISTER");
        c.expect("ERR Usage: REGISTER <username> <password>");
        c.send("LOGIN user1");
        c.expect("ERR Usage: LOGIN <username> <password>");
    }

    @Test
    void wrongPasswordAndUnknownUserLookTheSame() {
        c.send("REGISTER user1 pass1");
        c.read();
        c.send("LOGIN user1 wrong");
        c.expect("ERR Wrong username or password");
        c.send("LOGIN nobody pass1");
        c.expect("ERR Wrong username or password");
    }

    @Test
    void alreadyLoggedIn() {
        c.loginAs("user1");
        c.send("LOGIN user1 pass1");
        c.expect("ERR Already logged in as user1");
        c.send("REGISTER user2 pass2");
        c.expect("ERR Already logged in as user1");
    }

    @Test
    void sameAccountOnTwoConnections() {
        c.loginAs("user1");
        TestClient second = connect();
        second.send("LOGIN user1 pass1");
        second.expect("OK Logged in as user1");
    }

    @Test
    void everythingElseNeedsLogin() {
        for (String line : List.of("JOIN room1", "MSG room1 hi", "HISTORY room1 5")) {
            c.send(line);
            c.expect("ERR Log in first");
        }
    }

    @Test
    void unknownVerb() {
        c.send("HELLO");
        c.expect("ERR Unknown command. Commands: REGISTER LOGIN JOIN MSG HISTORY QUIT");
    }

    @Test
    void telnetStyleTyping() {
        c.sendRaw("register user1 pass1\r\n");
        c.expect("OK Registered user1. Now log in.");
        c.sendRaw("  LoGiN   user1   pass1  \r\n");
        c.expect("OK Logged in as user1");
        c.sendRaw("quit\r\n");
        c.expect("OK Bye");
    }

    @Test
    void blankLinesAreIgnored() {
        c.send("");
        c.send("   ");
        c.send("QUIT");
        c.expect("OK Bye");
    }

    @Test
    void tooLongLineIsRefusedAndTheConnectionSurvives() {
        String line = "MSG room1 " + "x".repeat(1015);
        assertEquals(1025, line.length());
        c.send(line);
        c.expect("ERR Line too long (max 1024 characters)");
        c.send("QUIT");
        c.expect("OK Bye");
    }

    @Test
    void theLogNeverShowsAPassword() {
        PrintStream realOut = System.out;
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        System.setOut(new PrintStream(buffer, true, StandardCharsets.UTF_8));
        try {
            c.send("REGISTER user1 s3cretPw");
            c.expect("OK Registered user1. Now log in.");
            c.send("LOGIN user1 wr0ngPw");
            c.expect("ERR Wrong username or password");
            c.send("LOGIN user1 s3cretPw");
            c.expect("OK Logged in as user1");
            c.send("QUIT");
            c.expect("OK Bye");
            assertNull(c.read());
        } finally {
            System.setOut(realOut);
        }
        String log = buffer.toString(StandardCharsets.UTF_8);
        assertTrue(log.contains("registered user1"), log);
        assertTrue(log.contains("login failed user1"), log);
        assertTrue(log.contains("login ok user1"), log);
        assertFalse(log.contains("s3cretPw"), log);
        assertFalse(log.contains("wr0ngPw"), log);
    }

    @Test
    void aDatabaseErrorIsReportedAndTheConnectionStays() {
        db.close(); // every query now fails
        c.send("LOGIN user1 pass1");
        c.expect("ERR Server error, try again");
        c.send("QUIT");
        c.expect("OK Bye");
    }

    @Test
    void aSecondServerOnTheSamePortCannotStart() {
        ChatServer second = new ChatServer(server.port(), accounts, messages);
        assertThrows(IOException.class, second::start);
        second.close(); // closing a server that never started must not fail
    }

    @Test
    void closingTheServerTellsClientsAndFreesThePort() {
        int port = server.port();
        server.close();
        c.expect("* Server is shutting down");
        assertNull(c.read());
        assertThrows(IOException.class, () -> new Socket("127.0.0.1", port).close());
    }

    @Test
    void serverLinesEndWithCarriageReturnAndLineFeed() throws IOException {
        // Telnet (and the Windows console) need both characters to start a new line at the left edge.
        try (Socket socket = new Socket("127.0.0.1", server.port())) {
            socket.setSoTimeout(5_000);
            ByteArrayOutputStream firstLine = new ByteArrayOutputStream();
            int b;
            while ((b = socket.getInputStream().read()) != -1) {
                firstLine.write(b);
                if (b == '\n') {
                    break;
                }
            }
            assertEquals("OK Welcome. Commands: REGISTER LOGIN JOIN MSG HISTORY QUIT\r\n",
                    firstLine.toString(StandardCharsets.UTF_8));
        }
    }
}
