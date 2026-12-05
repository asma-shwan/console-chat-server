package chat.server;

import java.io.IOException;
import java.net.ServerSocket;
import java.net.Socket;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The chat server: it listens on a TCP port and gives every client that connects its own thread.
 *
 * Threads in the server:
 *   - one "accept" thread that waits for new connections;
 *   - one thread per connected client (see ClientHandler).
 */
public final class ChatServer implements AutoCloseable {

    private static final long WAIT_FOR_THREAD_MILLIS = 2_000;

    private final int requestedPort;
    private final AccountService accounts;
    private final MessageStore messages;
    private final Rooms rooms = new Rooms();
    private final MessageFormatter formatter = new MessageFormatter(ZoneId.systemDefault());

    // Every connected client and the thread that serves it. The accept thread adds entries,
    // client threads remove their own, and close() reads them all, so the map must be thread-safe.
    private final Map<ClientHandler, Thread> clients = new ConcurrentHashMap<>();

    private ServerSocket serverSocket;
    private Thread acceptThread;
    private boolean closed;

    /** Port 0 means "any free port"; the tests use that. */
    public ChatServer(int port, AccountService accounts, MessageStore messages) {
        this.requestedPort = port;
        this.accounts = accounts;
        this.messages = messages;
    }

    /** Opens the port and starts accepting clients in the background. Fails when the port is already in use. */
    public void start() throws IOException {
        serverSocket = new ServerSocket(requestedPort);
        acceptThread = new Thread(this::acceptClients, "accept");
        acceptThread.start();
    }

    /** The port the server is really listening on. */
    public int port() {
        return serverSocket.getLocalPort();
    }

    // Runs on the accept thread: wait for a client, hand it to a new thread, wait for the next one.
    private void acceptClients() {
        int clientNumber = 0;
        while (!serverSocket.isClosed()) {
            try {
                Socket socket = serverSocket.accept();
                ClientHandler handler = new ClientHandler(socket, this);
                // The assignment asks for a separate thread for each client.
                Thread thread = new Thread(handler, "client-" + (++clientNumber));
                clients.put(handler, thread);
                thread.start();
            } catch (IOException e) {
                if (!serverSocket.isClosed()) {
                    ServerLog.log("could not accept a connection: " + e.getMessage());
                }
            }
        }
    }

    /**
     * Stops the server: no new clients, every connected client is told and disconnected,
     * and all threads are given a moment to finish. Calling it a second time does nothing.
     *
     * It is synchronized so that two callers (for example Ctrl+C and a test) cannot both run it at once.
     */
    @Override
    public synchronized void close() {
        if (closed || serverSocket == null) {
            return;
        }
        closed = true;
        try {
            serverSocket.close(); // makes accept() fail, which ends the accept thread
        } catch (IOException e) {
            // nothing useful to do
        }
        waitFor(acceptThread); // after this, no new client can appear

        List<ClientHandler> connected = new ArrayList<>(clients.keySet());
        List<Thread> clientThreads = new ArrayList<>(clients.values());

        // Say goodbye from a helper thread. A client that has stopped reading would make the
        // goodbye wait forever; this way the server waits only a moment and then carries on.
        Thread goodbye = new Thread(() -> {
            for (ClientHandler client : connected) {
                client.send(Replies.SHUTTING_DOWN);
            }
        }, "goodbye");
        goodbye.setDaemon(true); // a daemon thread never keeps the program alive
        goodbye.start();
        waitFor(goodbye);

        for (ClientHandler client : connected) {
            // Closing the socket makes that client's thread stop reading and finish. It also frees
            // any thread that was stuck sending to this client.
            client.closeSocket();
        }
        for (Thread thread : clientThreads) {
            waitFor(thread);
        }
    }

    private static void waitFor(Thread thread) {
        try {
            thread.join(WAIT_FOR_THREAD_MILLIS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    // ----- used by ClientHandler -----

    AccountService accounts() {
        return accounts;
    }

    MessageStore messages() {
        return messages;
    }

    Rooms rooms() {
        return rooms;
    }

    MessageFormatter formatter() {
        return formatter;
    }

    /** Called by a client's thread when its connection has ended. */
    void clientFinished(ClientHandler client) {
        clients.remove(client);
    }
}
