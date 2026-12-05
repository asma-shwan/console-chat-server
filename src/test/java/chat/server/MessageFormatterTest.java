package chat.server;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import org.junit.jupiter.api.Test;

class MessageFormatterTest {

    // 5 December 2026, 14:05:30 UTC
    private final long at = ZonedDateTime.of(2026, 12, 5, 14, 5, 30, 0, ZoneOffset.UTC).toInstant().toEpochMilli();
    private final MessageFormatter utc = new MessageFormatter(ZoneOffset.UTC);

    @Test
    void liveMessageShowsRoomTimeNameAndText() {
        assertEquals("[room1] 14:05 user1: Hello all!", utc.live("room1", "user1", "Hello all!", at));
    }

    @Test
    void historyLineAlsoShowsTheDate() {
        assertEquals("[room1] 2026-12-05 14:05 user1: Hello all!",
                utc.history(new StoredMessage("room1", "user1", "Hello all!", at)));
    }

    @Test
    void historyHeaderAndEnd() {
        assertEquals("--- room1: last 1 messages ---", utc.historyHeader("room1", 1));
        assertEquals("--- end ---", MessageFormatter.HISTORY_END);
    }

    @Test
    void theTimeZoneIsApplied() {
        MessageFormatter baghdad = new MessageFormatter(ZoneId.of("Asia/Baghdad"));
        assertEquals("[room1] 17:05 user1: hi", baghdad.live("room1", "user1", "hi", at));
    }
}
