package chat.server;

import java.io.IOException;
import java.sql.SQLException;
import java.util.OptionalInt;

/**
 * Starts the chat server.
 *
 *     java -jar chat-server.jar [port] [database-file]
 *
 * Without arguments it listens on port 5050 and keeps its data in chat.db in the current folder.
 * Stop it with Ctrl+C.
 */
public final class ServerMain {

    public static final int DEFAULT_PORT = 5050;
    public static final String DEFAULT_DATABASE = "chat.db";

    private ServerMain() {
        // only main(); never created
    }

    public static void main(String[] args) {
        if (args.length > 2) {
            fail("Usage: java -jar chat-server.jar [port] [database-file]");
        }
        int port = DEFAULT_PORT;
        if (args.length >= 1) {
            OptionalInt given = parsePort(args[0]);
            if (given.isEmpty()) {
                fail("Port must be a number from 1 to 65535");
            }
            port = given.getAsInt();
        }
        String databaseFile = args.length >= 2 ? args[1] : DEFAULT_DATABASE;

        Database database = openDatabase(databaseFile);
        ChatServer server = new ChatServer(port, new AccountService(database, new PasswordHasher()),
                new MessageStore(database));
        try {
            server.start();
        } catch (IOException e) {
            database.close();
            fail("Cannot listen on port " + port + ": " + e.getMessage());
        }
        ServerLog.log("Chat server listening on port " + port + ", database " + databaseFile);
        ServerLog.log("Press Ctrl+C to stop");

        // Runs when the program is asked to stop (Ctrl+C): say goodbye to the clients, then close the file.
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            server.close();
            database.close();
            ServerLog.log("Server stopped");
        }, "shutdown"));
        // main() ends here, but the program keeps running: the server's accept thread is still alive.
    }

    /** A port number from 1 to 65535, or empty when the text is not one. */
    static OptionalInt parsePort(String text) {
        try {
            int port = Integer.parseInt(text);
            return port >= 1 && port <= 65535 ? OptionalInt.of(port) : OptionalInt.empty();
        } catch (NumberFormatException notANumber) {
            return OptionalInt.empty();
        }
    }

    private static Database openDatabase(String file) {
        try {
            return new Database(file);
        } catch (SQLException e) {
            fail("Cannot open database " + file + ": " + e.getMessage());
            return null; // never reached: fail() ends the program
        }
    }

    /** Prints one clear line and ends the program with exit code 1. */
    private static void fail(String message) {
        System.err.println(message);
        System.exit(1);
    }
}
