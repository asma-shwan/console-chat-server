package chat.server;

/** Every line of text the server can answer with, in one place. */
final class Replies {

    private static final String COMMANDS = "Commands: REGISTER LOGIN JOIN MSG HISTORY QUIT";

    static final String WELCOME = "OK Welcome. " + COMMANDS;
    static final String BYE = "OK Bye";

    static final String NAME_TAKEN = "ERR Username already taken";
    static final String BAD_USERNAME = "ERR Username must be 3 to 16 letters, digits or underscore";
    static final String BAD_PASSWORD = "ERR Password must be 4 to 64 characters without spaces";
    static final String BAD_ROOM = "ERR Room name must be 1 to 20 letters, digits, underscore or dash";
    static final String BAD_TEXT = "ERR Message must be 1 to 500 characters";
    static final String BAD_COUNT = "ERR Count must be a number from 1 to 100";
    static final String WRONG_LOGIN = "ERR Wrong username or password";
    static final String LOG_IN_FIRST = "ERR Log in first";
    static final String UNKNOWN = "ERR Unknown command. " + COMMANDS;
    static final String TOO_LONG = "ERR Line too long (max " + Validation.MAX_LINE_LENGTH + " characters)";
    static final String SERVER_ERROR = "ERR Server error, try again";

    static final String USAGE_REGISTER = "ERR Usage: REGISTER <username> <password>";
    static final String USAGE_LOGIN = "ERR Usage: LOGIN <username> <password>";
    static final String USAGE_JOIN = "ERR Usage: JOIN <room>";
    static final String USAGE_MSG = "ERR Usage: MSG <room> <text>";
    static final String USAGE_HISTORY = "ERR Usage: HISTORY <room> [count]";

    static final String SHUTTING_DOWN = "* Server is shutting down";

    private Replies() {
        // only constants and static methods; never created
    }

    static String registered(String name) {
        return "OK Registered " + name + ". Now log in.";
    }

    static String loggedIn(String name) {
        return "OK Logged in as " + name;
    }

    static String alreadyLoggedIn(String name) {
        return "ERR Already logged in as " + name;
    }

    static String joined(String room) {
        return "OK Joined " + room;
    }

    static String alreadyIn(String room) {
        return "OK Already in " + room;
    }

    static String joinFirst(String room) {
        return "ERR Join " + room + " first";
    }

    static String joinedNotice(String name, String room) {
        return "* " + name + " joined " + room;
    }

    static String leftNotice(String name, String room) {
        return "* " + name + " left " + room;
    }
}
