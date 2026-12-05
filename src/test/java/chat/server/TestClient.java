package chat.server;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.UncheckedIOException;
import java.io.Writer;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;

/**
 * A plain socket that talks to the server the way telnet would: it sends text lines and reads text lines.
 * The tests use it instead of the real client, so they check the server on its own.
 */
public final class TestClient implements AutoCloseable {

    private static final int READ_TIMEOUT_MILLIS = 5_000;

    private final Socket socket;
    private final BufferedReader in;
    private final Writer out;

    /** Connects to the server on this computer and reads away the welcome line. */
    public TestClient(int port) {
        try {
            socket = new Socket("127.0.0.1", port);
            socket.setSoTimeout(READ_TIMEOUT_MILLIS);
            in = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
            out = new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        expect("OK Welcome. Commands: REGISTER LOGIN JOIN MSG HISTORY QUIT");
    }

    /** Sends one line, ending it the normal way. */
    public void send(String line) {
        sendRaw(line + "\n");
    }

    /** Sends exactly this text, for tests that need their own line ending. */
    public void sendRaw(String text) {
        try {
            out.write(text);
            out.flush();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** The next line from the server, or null when the server has closed the connection. */
    public String read() {
        try {
            return in.readLine();
        } catch (SocketTimeoutException e) {
            throw new AssertionError("no line from the server within 5 seconds");
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    public void expect(String exact) {
        assertEquals(exact, read());
    }

    public void expectMatch(String regex) {
        String line = read();
        assertTrue(line != null && line.matches(regex), "expected a line matching " + regex + " but got: " + line);
    }

    /** Registers the name with password "pass1" and logs in. */
    public void loginAs(String name) {
        send("REGISTER " + name + " pass1");
        expect("OK Registered " + name + ". Now log in.");
        send("LOGIN " + name + " pass1");
        expect("OK Logged in as " + name);
    }

    @Override
    public void close() {
        try {
            socket.close();
        } catch (IOException e) {
            // already closed
        }
    }
}
