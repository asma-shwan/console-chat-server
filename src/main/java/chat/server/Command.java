package chat.server;

import java.util.List;
import java.util.Locale;

/**
 * One line received from a client, split into the verb (REGISTER, LOGIN, ...)
 * and the rest of the line.
 *
 * Example: "MSG room1 Hello all!" gives verb "MSG" and rest "room1 Hello all!".
 */
public record Command(String verb, String rest) {

    /** Splits a raw line. The verb is turned into capitals, so "login" works like "LOGIN". */
    public static Command parse(String line) {
        String trimmed = line.strip();
        String[] parts = trimmed.split("\\s+", 2);
        String verb = parts[0].toUpperCase(Locale.ROOT);
        String rest = parts.length > 1 ? parts[1].strip() : "";
        return new Command(verb, rest);
    }

    /**
     * The arguments after the verb, split on spaces into at most {@code limit} parts.
     * The last part keeps its spaces, so a message text stays in one piece.
     */
    public List<String> args(int limit) {
        if (rest.isEmpty()) {
            return List.of();
        }
        return List.of(rest.split("\\s+", limit));
    }
}
