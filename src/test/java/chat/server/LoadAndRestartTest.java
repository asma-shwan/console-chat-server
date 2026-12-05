package chat.server;

import static chat.server.Lines.old;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

@Timeout(60)
class LoadAndRestartTest extends ServerTestBase {

    private static final int CLIENTS = 10;
    private static final int MESSAGES_EACH = 20;

    @Test
    void tenClientsSendTwentyMessagesEachAtTheSameMoment() throws Exception {
        List<TestClient> clients = new ArrayList<>();
        for (int i = 0; i < CLIENTS; i++) {
            TestClient client = connect();
            client.loginAs("usr" + i);
            client.send("JOIN room1");
            client.expect("OK Joined room1");
            clients.add(client);
        }
        // read away the "joined" notices: client j saw everyone who joined after it
        for (int j = 0; j < CLIENTS; j++) {
            for (int k = j + 1; k < CLIENTS; k++) {
                clients.get(j).expect("* usr" + k + " joined room1");
            }
        }

        Set<String> expected = new HashSet<>();
        CountDownLatch start = new CountDownLatch(1);
        List<Thread> senders = new ArrayList<>();
        for (int i = 0; i < CLIENTS; i++) {
            TestClient client = clients.get(i);
            String name = "usr" + i;
            for (int n = 0; n < MESSAGES_EACH; n++) {
                expected.add(name + ": " + name + "-" + n);
            }
            Thread sender = new Thread(() -> {
                try {
                    start.await();
                } catch (InterruptedException e) {
                    return;
                }
                for (int n = 0; n < MESSAGES_EACH; n++) {
                    client.send("MSG room1 " + name + "-" + n);
                }
            });
            senders.add(sender);
            sender.start();
        }
        start.countDown(); // all ten start sending at the same moment
        for (Thread sender : senders) {
            sender.join();
        }

        Pattern message = Pattern.compile("\\[room1\\] \\d\\d:\\d\\d (usr\\d: usr\\d-\\d+)");
        for (TestClient client : clients) {
            Set<String> received = new HashSet<>();
            for (int n = 0; n < CLIENTS * MESSAGES_EACH; n++) {
                String line = client.read();
                Matcher m = message.matcher(line);
                assertTrue(m.matches(), "unexpected line: " + line);
                assertTrue(received.add(m.group(1)), "received twice: " + line);
            }
            assertEquals(expected, received);
        }
        assertEquals(CLIENTS * MESSAGES_EACH, count("SELECT COUNT(*) FROM messages"));
    }

    @Test
    void accountsAndHistorySurviveARestart() throws Exception {
        TestClient a = connect();
        a.loginAs("user1");
        a.send("JOIN room1");
        a.read();
        a.send("MSG room1 before");
        a.read();

        restartServer();

        TestClient c = connect();
        c.send("LOGIN user1 pass1");
        c.expect("OK Logged in as user1");
        c.send("JOIN room1");
        c.expect("OK Joined room1");
        c.send("HISTORY room1 5");
        c.expect("--- room1: last 1 messages ---");
        c.expectMatch(old("room1", "user1", "before"));
        c.expect("--- end ---");
    }
}
