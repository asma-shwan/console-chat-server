package chat.server;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.OptionalInt;
import org.junit.jupiter.api.Test;

class ServerMainTest {

    @Test
    void parsePortAcceptsRealPortNumbers() {
        assertEquals(OptionalInt.of(5050), ServerMain.parsePort("5050"));
        assertEquals(OptionalInt.of(1), ServerMain.parsePort("1"));
        assertEquals(OptionalInt.of(65535), ServerMain.parsePort("65535"));
    }

    @Test
    void parsePortRefusesEverythingElse() {
        for (String bad : List.of("0", "65536", "-1", "abc", "", "50 50")) {
            assertEquals(OptionalInt.empty(), ServerMain.parsePort(bad), "port: '" + bad + "'");
        }
    }

    @Test
    void defaults() {
        assertEquals(5050, ServerMain.DEFAULT_PORT);
        assertEquals("chat.db", ServerMain.DEFAULT_DATABASE);
    }
}
