package chat.server;

import java.util.OptionalInt;
import java.util.regex.Pattern;

/** The rules for what a username, password, room name, message and history count may look like. */
public final class Validation {

    /** A line from a client may not be longer than this. */
    public static final int MAX_LINE_LENGTH = 1024;

    private static final Pattern USERNAME = Pattern.compile("[A-Za-z0-9_]{3,16}");
    private static final Pattern ROOM_NAME = Pattern.compile("[A-Za-z0-9_-]{1,20}");

    private static final int MIN_PASSWORD_LENGTH = 4;
    private static final int MAX_PASSWORD_LENGTH = 64;
    private static final int MAX_MESSAGE_LENGTH = 500;
    private static final int MAX_HISTORY_COUNT = 100;

    private Validation() {
        // only static methods; never created
    }

    /** 3 to 16 English letters, digits or underscore. */
    public static boolean isUsername(String s) {
        return USERNAME.matcher(s).matches();
    }

    /** 4 to 64 characters with no space in it, because the password is one word in the protocol. */
    public static boolean isPassword(String s) {
        boolean lengthOk = s.length() >= MIN_PASSWORD_LENGTH && s.length() <= MAX_PASSWORD_LENGTH;
        boolean hasSpace = s.chars().anyMatch(Character::isWhitespace);
        return lengthOk && !hasSpace;
    }

    /** 1 to 20 English letters, digits, underscore or dash. */
    public static boolean isRoomName(String s) {
        return ROOM_NAME.matcher(s).matches();
    }

    /** 1 to 500 characters, not counting spaces at the start and end. Any language. */
    public static boolean isMessageText(String s) {
        int length = s.strip().length();
        return length >= 1 && length <= MAX_MESSAGE_LENGTH;
    }

    /** The number in "HISTORY room1 5": a whole number from 1 to 100, or empty when it is not. */
    public static OptionalInt historyCount(String s) {
        try {
            int count = Integer.parseInt(s);
            if (count >= 1 && count <= MAX_HISTORY_COUNT) {
                return OptionalInt.of(count);
            }
            return OptionalInt.empty();
        } catch (NumberFormatException notANumber) {
            return OptionalInt.empty();
        }
    }
}
