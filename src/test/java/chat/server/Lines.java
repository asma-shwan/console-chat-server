package chat.server;

import java.util.regex.Pattern;

/** Patterns for the two kinds of chat line, for tests that cannot know the exact time. */
final class Lines {

    private Lines() {
    }

    /** A message that was just sent, e.g. "[room1] 14:05 user1: Hello all!" */
    static String live(String room, String user, String text) {
        return "\\[" + room + "\\] \\d\\d:\\d\\d " + user + ": " + Pattern.quote(text);
    }

    /** A message from history, e.g. "[room1] 2026-12-05 14:05 user1: Hello all!" */
    static String old(String room, String user, String text) {
        return "\\[" + room + "\\] \\d{4}-\\d\\d-\\d\\d \\d\\d:\\d\\d " + user + ": " + Pattern.quote(text);
    }
}
