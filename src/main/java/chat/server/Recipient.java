package chat.server;

/**
 * Anything a line of text can be sent to. In the server this is a connected client;
 * in the tests it is a simple object that remembers the lines.
 */
public interface Recipient {

    /** Sends one line. Must not throw: a recipient that cannot be reached deals with that itself. */
    void send(String line);
}
