package chat.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import chat.server.ServerTestBase;
import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

/** Runs the real client against a real server; the "keyboard" is a prepared text. */
@Timeout(30)
class ChatClientTest extends ServerTestBase {

    private static final String WELCOME = "OK Welcome. Commands: REGISTER LOGIN JOIN MSG HISTORY QUIT";

    private int exitCode;

    /** Runs the client with this text as the typed input and returns the lines it printed. */
    private List<String> run(String host, int port, String typed) {
        ByteArrayOutputStream screen = new ByteArrayOutputStream();
        ChatClient client = new ChatClient(host, port, new BufferedReader(new StringReader(typed)),
                new PrintStream(screen, true, StandardCharsets.UTF_8));
        exitCode = client.run();
        return screen.toString(StandardCharsets.UTF_8).lines().toList();
    }

    private List<String> run(String typed) {
        return run("127.0.0.1", server.port(), typed);
    }

    @Test
    void aScriptedSessionPrintsExactlyWhatTheServerSends() {
        List<String> out = run("REGISTER user1 pass1\nLOGIN user1 pass1\nJOIN room1\nMSG room1 Hello all!\nQUIT\n");
        assertEquals(7, out.size(), out.toString());
        assertEquals(WELCOME, out.get(0));
        assertEquals("OK Registered user1. Now log in.", out.get(1));
        assertEquals("OK Logged in as user1", out.get(2));
        assertEquals("OK Joined room1", out.get(3));
        assertTrue(out.get(4).matches("\\[room1\\] \\d\\d:\\d\\d user1: Hello all!"), out.get(4));
        assertEquals("OK Bye", out.get(5));
        assertEquals("Disconnected from server.", out.get(6));
        assertEquals(0, exitCode);
    }

    @Test
    void endOfInputWithoutQuitStillShowsTheAnswers() {
        List<String> out = run("LOGIN nobody pass1\n"); // the typed text ends without QUIT
        assertEquals(List.of(WELCOME, "ERR Wrong username or password", "Disconnected from server."), out);
        assertEquals(0, exitCode);
    }

    @Test
    void kurdishTextGoesThroughTheClient() {
        List<String> out = run("REGISTER user1 pass1\nLOGIN user1 pass1\nJOIN room1\nMSG room1 سڵاو، چۆنی؟\nQUIT\n");
        assertTrue(out.get(4).matches("\\[room1\\] \\d\\d:\\d\\d user1: سڵاو، چۆنی؟"), out.toString());
    }

    @Test
    void cannotConnect() {
        int port = server.port();
        server.close(); // now nothing listens on that port
        List<String> out = run("127.0.0.1", port, "QUIT\n");
        assertEquals(1, out.size(), out.toString());
        assertTrue(out.get(0).startsWith("Cannot connect to 127.0.0.1:" + port + ": "), out.get(0));
        assertEquals(1, exitCode);
    }

    @Test
    void unknownHost() {
        // "[not-an-address]" is refused by Java itself, so this test never asks the network (DNS) anything.
        List<String> out = run("[not-an-address]", 5050, "QUIT\n");
        assertEquals(List.of("Cannot connect to [not-an-address]:5050: unknown host"), out);
        assertEquals(1, exitCode);
    }
}
