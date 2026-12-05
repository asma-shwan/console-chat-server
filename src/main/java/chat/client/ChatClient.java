package chat.client;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.PrintStream;
import java.io.Writer;
import java.net.Socket;
import java.net.UnknownHostException;
import java.nio.charset.StandardCharsets;

/**
 * The chat client. It knows nothing about the commands: it sends every line you type to the
 * server exactly as it is, and prints every line the server sends.
 *
 * It uses two threads, because it has to wait for two things at once:
 *   - the keyboard thread waits for you to type a line, and sends it;
 *   - the main thread waits for lines from the server, and prints them.
 */
public final class ChatClient {

    public static final String DEFAULT_HOST = "localhost";
    public static final int DEFAULT_PORT = 5050;

    private final String host;
    private final int port;
    private final BufferedReader keyboard;
    private final PrintStream screen;

    public ChatClient(String host, int port, BufferedReader keyboard, PrintStream screen) {
        this.host = host;
        this.port = port;
        this.keyboard = keyboard;
        this.screen = screen;
    }

    /**
     * Connects and chats until the server closes the connection.
     * Returns the exit code for the program: 0 normally, 1 when the server could not be reached.
     */
    public int run() {
        Socket socket;
        try {
            socket = new Socket(host, port);
        } catch (UnknownHostException e) {
            screen.println("Cannot connect to " + host + ":" + port + ": unknown host");
            return 1;
        } catch (IOException e) {
            screen.println("Cannot connect to " + host + ":" + port + ": " + e.getMessage());
            return 1;
        }

        try (socket) {
            // Text on the network is always UTF-8, whatever the computer's own setting is.
            BufferedReader fromServer = new BufferedReader(
                    new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
            Writer toServer = new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8);

            Thread keyboardThread = new Thread(() -> sendTypedLines(socket, toServer), "keyboard");
            // A daemon thread does not keep the program alive. Without this, the program would hang
            // after the server has gone, because this thread is still waiting for you to type.
            keyboardThread.setDaemon(true);
            keyboardThread.start();

            String line;
            while ((line = fromServer.readLine()) != null) {
                screen.println(line);
            }
        } catch (IOException e) {
            // the connection broke; that is reported below like any other end of the connection
        }
        screen.println("Disconnected from server.");
        return 0;
    }

    // Runs on the keyboard thread.
    private void sendTypedLines(Socket socket, Writer toServer) {
        try {
            String line;
            while ((line = keyboard.readLine()) != null) {
                toServer.write(line);
                toServer.write("\n");
                toServer.flush();
            }
            // No more input (Ctrl+D, Ctrl+Z, or the end of a piped file). Tell the server we are
            // done sending, but keep the connection open so its last answers can still be printed.
            socket.shutdownOutput();
        } catch (IOException e) {
            // the connection is gone; the main thread notices that and ends the program
        }
    }
}
