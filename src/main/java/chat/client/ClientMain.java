package chat.client;

import java.io.BufferedReader;
import java.io.Console;
import java.io.InputStreamReader;
import java.nio.charset.Charset;

/**
 * Starts the chat client.
 *
 *     java -jar chat-client.jar [host] [port]
 *
 * Without arguments it connects to localhost on port 5050.
 * Then type the commands: REGISTER, LOGIN, JOIN, MSG, HISTORY, QUIT.
 */
public final class ClientMain {

    private ClientMain() {
        // only main(); never created
    }

    public static void main(String[] args) {
        if (args.length > 2) {
            fail("Usage: java -jar chat-client.jar [host] [port]");
        }
        String host = args.length >= 1 ? args[0] : ChatClient.DEFAULT_HOST;
        int port = ChatClient.DEFAULT_PORT;
        if (args.length >= 2) {
            port = parsePort(args[1]);
            if (port == -1) {
                fail("Port must be a number from 1 to 65535");
            }
        }
        BufferedReader keyboard = new BufferedReader(new InputStreamReader(System.in, keyboardCharset()));
        int exitCode = new ChatClient(host, port, keyboard, System.out).run();
        System.exit(exitCode);
    }

    /** The port number, or -1 when the text is not a number from 1 to 65535. */
    private static int parsePort(String text) {
        try {
            int port = Integer.parseInt(text);
            return port >= 1 && port <= 65535 ? port : -1;
        } catch (NumberFormatException notANumber) {
            return -1;
        }
    }

    // What you type arrives in the terminal's own character set, which is not always UTF-8 (Windows).
    private static Charset keyboardCharset() {
        Console console = System.console();
        return console != null ? console.charset() : Charset.defaultCharset();
    }

    private static void fail(String message) {
        System.err.println(message);
        System.exit(1);
    }
}
