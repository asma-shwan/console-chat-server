package chat.server;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.sql.SQLException;
import java.util.List;
import java.util.OptionalLong;

/**
 * One connected client. The server runs each ClientHandler on its own thread.
 *
 * The thread reads one line at a time, works out which command it is, does it, and sends the answer.
 */
final class ClientHandler implements Runnable, Recipient {

    private final Socket socket;
    private final ChatServer server;
    private final BufferedReader in;
    private final BufferedWriter out;
    private final String address;

    // Who is logged in on this connection; null until LOGIN succeeds.
    // Only this client's own thread reads and writes these two fields, so they need no lock.
    private String username;
    private long userId;

    ClientHandler(Socket socket, ChatServer server) throws IOException {
        this.socket = socket;
        this.server = server;
        this.in = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
        this.out = new BufferedWriter(new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8));
        this.address = socket.getRemoteSocketAddress().toString();
    }

    /** The life of one connection: welcome, then command after command until QUIT or the client is gone. */
    @Override
    public void run() {
        ServerLog.log("connection opened from " + address);
        try {
            send(Replies.WELCOME);
            String line;
            while ((line = in.readLine()) != null) {
                boolean keepGoing = handleLine(line);
                if (!keepGoing) {
                    break;
                }
            }
        } catch (IOException e) {
            // the client went away without saying QUIT; cleanup() below handles it
        } finally {
            cleanup();
        }
    }

    /** Handles one line. Returns false when the connection should end (after QUIT). */
    private boolean handleLine(String line) {
        if (line.length() > Validation.MAX_LINE_LENGTH) {
            send(Replies.TOO_LONG);
            return true;
        }
        Command command = Command.parse(line);
        if (command.verb().isEmpty()) {
            return true; // a blank line: ignore it
        }
        try {
            switch (command.verb()) {
                case "REGISTER" -> register(command);
                case "LOGIN" -> login(command);
                case "JOIN", "MSG", "HISTORY" -> {
                    if (username == null) {
                        send(Replies.LOG_IN_FIRST);
                    } else {
                        send(Replies.UNKNOWN);
                    }
                }
                case "QUIT" -> {
                    send(Replies.BYE);
                    return false;
                }
                default -> send(Replies.UNKNOWN);
            }
        } catch (SQLException e) {
            ServerLog.log("database error: " + e.getMessage());
            send(Replies.SERVER_ERROR);
        }
        return true;
    }

    private void register(Command command) throws SQLException {
        if (username != null) {
            send(Replies.alreadyLoggedIn(username));
            return;
        }
        List<String> args = command.args(2);
        if (args.size() < 2) {
            send(Replies.USAGE_REGISTER);
            return;
        }
        String name = args.get(0);
        String password = args.get(1);
        if (!Validation.isUsername(name)) {
            send(Replies.BAD_USERNAME);
            return;
        }
        if (!Validation.isPassword(password)) {
            send(Replies.BAD_PASSWORD);
            return;
        }
        if (server.accounts().register(name, password)) {
            ServerLog.log("registered " + name);
            send(Replies.registered(name));
        } else {
            send(Replies.NAME_TAKEN);
        }
    }

    private void login(Command command) throws SQLException {
        if (username != null) {
            send(Replies.alreadyLoggedIn(username));
            return;
        }
        List<String> args = command.args(2);
        if (args.size() < 2) {
            send(Replies.USAGE_LOGIN);
            return;
        }
        String name = args.get(0);
        String password = args.get(1);
        // A name that could never be registered cannot log in, so the database is not even asked.
        OptionalLong id = Validation.isUsername(name) ? server.accounts().login(name, password) : OptionalLong.empty();
        if (id.isPresent()) {
            username = name;
            userId = id.getAsLong();
            ServerLog.log("login ok " + name);
            send(Replies.loggedIn(name));
        } else {
            // The name is only written to the log when it looks like a username,
            // in case somebody typed a password in the wrong place.
            ServerLog.log("login failed " + (Validation.isUsername(name) ? name : "(not a valid username)"));
            send(Replies.WRONG_LOGIN);
        }
    }

    /**
     * Sends one line to this client.
     *
     * It is synchronized because several threads may send to the same client at the same moment
     * (its own thread answering a command, and other clients' threads delivering chat messages).
     * The lock makes sure two lines never get mixed together.
     */
    @Override
    public synchronized void send(String line) {
        try {
            out.write(line);
            out.write("\n");
            out.flush();
        } catch (IOException e) {
            // This client cannot be reached any more. Closing the socket makes its own thread
            // stop reading and run cleanup().
            closeSocket();
        }
    }

    /** Closes the connection. Used by the server when it shuts down, and when sending fails. */
    void closeSocket() {
        try {
            socket.close();
        } catch (IOException e) {
            // it is already closed
        }
    }

    /** Runs once at the end of every connection, whatever the reason it ended. */
    private void cleanup() {
        closeSocket();
        server.clientFinished(this);
        ServerLog.log("connection closed from " + address + (username == null ? "" : " (" + username + ")"));
    }
}
