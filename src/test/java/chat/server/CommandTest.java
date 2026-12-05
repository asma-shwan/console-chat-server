package chat.server;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import org.junit.jupiter.api.Test;

class CommandTest {

    @Test
    void splitsVerbAndRest() {
        Command c = Command.parse("MSG room1 Hello all!");
        assertEquals("MSG", c.verb());
        assertEquals("room1 Hello all!", c.rest());
    }

    @Test
    void verbIsUpperCased() {
        assertEquals("LOGIN", Command.parse("login user1 pass1").verb());
    }

    @Test
    void toleratesExtraSpacesAndCarriageReturn() {
        Command c = Command.parse("  msg   room1   Hello   all!  \r");
        assertEquals("MSG", c.verb());
        assertEquals(List.of("room1", "Hello   all!"), c.args(2));
    }

    @Test
    void noArguments() {
        Command c = Command.parse("QUIT");
        assertEquals("", c.rest());
        assertEquals(List.of(), c.args(2));
    }

    @Test
    void blankLineHasEmptyVerb() {
        assertEquals("", Command.parse("   ").verb());
    }

    @Test
    void argsStopsSplittingAtLimit() {
        assertEquals(List.of("user1", "my pass"), Command.parse("REGISTER user1 my pass").args(2));
    }
}
