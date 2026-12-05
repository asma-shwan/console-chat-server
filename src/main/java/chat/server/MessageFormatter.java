package chat.server;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/** Turns a message into the line of text that is shown on screen. */
public final class MessageFormatter {

    /** The last line of a history block. */
    public static final String HISTORY_END = "--- end ---";

    private final DateTimeFormatter timeOnly;
    private final DateTimeFormatter dateAndTime;

    /** Times are shown in the given time zone (the server uses the zone of its own computer). */
    public MessageFormatter(ZoneId zone) {
        this.timeOnly = DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT).withZone(zone);
        this.dateAndTime = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm", Locale.ROOT).withZone(zone);
    }

    /** A message that was just sent: "[room1] 14:05 user1: Hello all!" */
    public String live(String room, String username, String content, long createdAt) {
        return "[" + room + "] " + timeOnly.format(Instant.ofEpochMilli(createdAt)) + " " + username + ": " + content;
    }

    /** An old message from the database, with its date: "[room1] 2026-12-05 14:05 user1: Hello all!" */
    public String history(StoredMessage m) {
        return "[" + m.room() + "] " + dateAndTime.format(Instant.ofEpochMilli(m.createdAt())) + " "
                + m.username() + ": " + m.content();
    }

    /** The first line of a history block: "--- room1: last 5 messages ---" */
    public String historyHeader(String room, int count) {
        return "--- " + room + ": last " + count + " messages ---";
    }
}
