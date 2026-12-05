package chat.server;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/** Prints what the server is doing on its own console, one line per event, with the time in front. */
final class ServerLog {

    private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private ServerLog() {
        // only a static method; never created
    }

    /** Never pass a password to this method. */
    static void log(String message) {
        System.out.println(LocalDateTime.now().format(STAMP) + " " + message);
    }
}
