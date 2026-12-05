package chat.server;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.OptionalInt;
import java.util.OptionalLong;

/**
 * One connected client. The server runs each ClientHandler on its own thread.
 *
 * The thread reads one line at a time, works out which command it is, does it, and sends the answer.
 */
final class ClientHandler implements Runnable, Recipient {

    /** "HISTORY room1" without a number shows this many messages. */
    private static final int DEFAULT_HISTORY_COUNT = 10;

    /**
     * Every line sent to a client ends like this: carriage return, then line feed.
     * Telnet needs both to start the next line at the left edge of the window.
     */
    private static final String LINE_END = "\r\n";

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
                case "JOIN" -> join(command);
                case "MSG" -> message(command);
                case "HISTORY" -> history(command);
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

    private void join(Command command) {
        if (username == null) {
            send(Replies.LOG_IN_FIRST);
            return;
        }
        String room = command.rest();
        if (room.isEmpty()) {
            send(Replies.USAGE_JOIN);
            return;
        }
        if (!Validation.isRoomName(room)) {
            send(Replies.BAD_ROOM);
            return;
        }
        // Entering the room and telling the people already in it is one step inside Rooms.
        boolean isNew = server.rooms().join(room, this, Replies.joinedNotice(username, room));
        if (!isNew) {
            send(Replies.alreadyIn(room));
            return;
        }
        ServerLog.log(username + " joined " + room);
        send(Replies.joined(room));
    }

    private void message(Command command) throws SQLException {
        if (username == null) {
            send(Replies.LOG_IN_FIRST);
            return;
        }
        List<String> args = command.args(2);
        if (args.size() < 2) {
            send(Replies.USAGE_MSG);
            return;
        }
        String room = args.get(0);
        String text = args.get(1);
        if (!Validation.isRoomName(room)) {
            send(Replies.BAD_ROOM);
            return;
        }
        if (!server.rooms().isMember(room, this)) {
            send(Replies.joinFirst(room));
            return;
        }
        if (!Validation.isMessageText(text)) {
            send(Replies.BAD_TEXT);
            return;
        }
        long createdAt = System.currentTimeMillis();
        // Save first, send second: if saving fails nothing is sent,
        // so what people saw on screen and what is in the history never disagree.
        server.messages().save(userId, room, text, createdAt);
        server.rooms().send(room, server.formatter().live(room, username, text, createdAt));
    }

    private void history(Command command) throws SQLException {
        if (username == null) {
            send(Replies.LOG_IN_FIRST);
            return;
        }
        List<String> args = command.args(2);
        if (args.isEmpty()) {
            send(Replies.USAGE_HISTORY);
            return;
        }
        String room = args.get(0);
        if (!Validation.isRoomName(room)) {
            send(Replies.BAD_ROOM);
            return;
        }
        if (!server.rooms().isMember(room, this)) {
            send(Replies.joinFirst(room));
            return;
        }
        int count = DEFAULT_HISTORY_COUNT;
        if (args.size() == 2) {
            OptionalInt asked = Validation.historyCount(args.get(1));
            if (asked.isEmpty()) {
                send(Replies.BAD_COUNT);
                return;
            }
            count = asked.getAsInt();
        }
        List<StoredMessage> oldMessages = server.messages().lastMessages(room, count);
        List<String> block = new ArrayList<>();
        block.add(server.formatter().historyHeader(room, oldMessages.size()));
        for (StoredMessage oldMessage : oldMessages) {
            block.add(server.formatter().history(oldMessage));
        }
        block.add(MessageFormatter.HISTORY_END);
        sendBlock(block);
    }

    /** Sends one line to this client. */
    @Override
    public void send(String line) {
        sendBlock(List.of(line));
    }

    /**
     * Sends several lines to this client as one unit.
     *
     * It is synchronized because several threads may send to the same client at the same moment
     * (its own thread answering a command, and other clients' threads delivering chat messages).
     * The lock makes sure lines never get mixed, and that nothing lands in the middle of a history block.
     */
    private synchronized void sendBlock(List<String> lines) {
        try {
            for (String line : lines) {
                out.write(line);
                out.write(LINE_END);
            }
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
        // Leave every room and tell the people who are still there.
        for (String room : server.rooms().leaveAll(this)) {
            server.rooms().send(room, Replies.leftNotice(username, room));
        }
        closeSocket();
        server.clientFinished(this);
        ServerLog.log("connection closed from " + address + (username == null ? "" : " (" + username + ")"));
    }
}
