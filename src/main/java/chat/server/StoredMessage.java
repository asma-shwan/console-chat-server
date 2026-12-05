package chat.server;

/** One chat message as it is read back from the database, with the sender's name. */
public record StoredMessage(String room, String username, String content, long createdAt) {
}
