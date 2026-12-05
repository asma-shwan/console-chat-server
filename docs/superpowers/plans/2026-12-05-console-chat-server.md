# Console Chat Server with Accounts Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** A Java TCP chat server with accounts and rooms, plus a thin console client, that does exactly what the teacher's assignment sheet asks.

**Architecture:** One Maven project. The server accepts TCP connections and runs one thread per client; each thread reads one text command per line, checks it, calls small service classes (accounts, messages, rooms) and writes readable text lines back. Accounts and messages live in one SQLite file through JDBC. The client only forwards typed lines and prints received lines.

**Tech Stack:** Java 21, Maven 3.9.16, SQLite through `org.xerial:sqlite-jdbc` 3.54.1.0, JUnit Jupiter 6.1.3.

**Spec:** `docs/superpowers/specs/2026-12-05-console-chat-server-design.md`. Read it first; section 1 is the teacher's sheet.

## Global Constraints

- Java 21 (`maven.compiler.release` = 21). Maven 3.9.16. Plugins: compiler 3.16.0, surefire 3.6.1, shade 3.6.2.
- The only runtime dependency is `org.xerial:sqlite-jdbc:3.54.1.0`. JUnit Jupiter 6.1.3 is test scope. No other library. If the SQLite driver prints an `SLF4J` warning at start-up, add `org.slf4j:slf4j-nop:1.7.36` (runtime) and nothing else.
- The protocol has exactly six verbs: `REGISTER`, `LOGIN`, `JOIN`, `MSG`, `HISTORY`, `QUIT`.
- The database has exactly the sheet's two tables, created by the sheet's statements with only `IF NOT EXISTS` added. No other table, column or index.
- Every SQL statement is a `PreparedStatement` with parameters.
- A password is never stored and never logged. The server never logs a raw `REGISTER` or `LOGIN` line.
- Text on the socket is UTF-8, set explicitly on every reader and writer.
- Nothing depends on the operating system. No shell script is needed to build or run.
- The code must be plain enough for a student to explain: short methods, clear names, and a one-line comment wherever a lock or a thread is used, saying why.
- Everything lives under `/home/legends/asmashwan/`. Never touch `/home/legends/asmashwan/.tools/platform-tools`.
- Every `Run:` line in this plan is executed inside the container, as:
  `docker exec asmashwan-dev bash -lc 'source /home/legends/asmashwan/.tools/java-env.sh && cd /home/legends/asmashwan/console-chat-server && <command>'`
- Work on git branch `build`. Commit after every task. Never push. Every commit message ends with `Co-Authored-By: Claude Fable 5.2 <noreply@anthropic.com>`.

### Exact reply texts

These are fixed. Tests assert them character for character.

| Constant in `Replies` | Text |
|---|---|
| `WELCOME` | `OK Welcome. Commands: REGISTER LOGIN JOIN MSG HISTORY QUIT` |
| `registered(name)` | `OK Registered user1. Now log in.` |
| `loggedIn(name)` | `OK Logged in as user1` |
| `joined(room)` | `OK Joined room1` |
| `alreadyIn(room)` | `OK Already in room1` |
| `BYE` | `OK Bye` |
| `NAME_TAKEN` | `ERR Username already taken` |
| `BAD_USERNAME` | `ERR Username must be 3 to 16 letters, digits or underscore` |
| `BAD_PASSWORD` | `ERR Password must be 4 to 64 characters without spaces` |
| `BAD_ROOM` | `ERR Room name must be 1 to 20 letters, digits, underscore or dash` |
| `BAD_TEXT` | `ERR Message must be 1 to 500 characters` |
| `BAD_COUNT` | `ERR Count must be a number from 1 to 100` |
| `WRONG_LOGIN` | `ERR Wrong username or password` |
| `alreadyLoggedIn(name)` | `ERR Already logged in as user1` |
| `LOG_IN_FIRST` | `ERR Log in first` |
| `joinFirst(room)` | `ERR Join room1 first` |
| `UNKNOWN` | `ERR Unknown command. Commands: REGISTER LOGIN JOIN MSG HISTORY QUIT` |
| `TOO_LONG` | `ERR Line too long (max 1024 characters)` |
| `SERVER_ERROR` | `ERR Server error, try again` |
| `USAGE_REGISTER` | `ERR Usage: REGISTER <username> <password>` |
| `USAGE_LOGIN` | `ERR Usage: LOGIN <username> <password>` |
| `USAGE_JOIN` | `ERR Usage: JOIN <room>` |
| `USAGE_MSG` | `ERR Usage: MSG <room> <text>` |
| `USAGE_HISTORY` | `ERR Usage: HISTORY <room> [count]` |
| `joinedNotice(name, room)` | `* user2 joined room1` |
| `leftNotice(name, room)` | `* user2 left room1` |
| `SHUTTING_DOWN` | `* Server is shutting down` |

## Review Focus

Inputs the spec implies but does not spell out as tests. Each has a test in the task named.

1. **Typing through telnet:** lower-case verbs, extra spaces, and lines ending in `\r\n` must work like the sheet's own lines. (Tasks 1 and 5)
2. **Kurdish and Arabic message text** must come back unchanged, live and from history. (Tasks 3 and 6)
3. **Quotes and SQL in a message or password** are stored as plain text and break nothing. (Tasks 3 and 6)
4. **Two people registering the same name at the same instant:** exactly one succeeds. (Task 3)
5. **Starting it wrong:** port already in use, a port that is not a number, a database path that cannot be opened, a client pointed at nothing. Each prints one clear line and exits with code 1, with no stack trace. (Tasks 5 and 7)

---

## File map

```
pom.xml
.gitignore
README.md
src/main/java/chat/server/
  Command.java           one parsed line: verb + the rest
  Validation.java        the length and character rules
  PasswordHasher.java    PBKDF2 hash and verify
  Database.java          opens SQLite, creates the two tables, owns the one connection
  AccountService.java    register, login
  StoredMessage.java     one row of history (record)
  MessageStore.java      save a message, read the last N of a room
  Recipient.java         anything a line can be sent to (interface)
  Rooms.java             who is in which room; send to a room
  MessageFormatter.java  turns a message into the text line shown on screen
  Replies.java           the exact reply texts above
  ServerLog.java         one timestamped log line on the server console
  ClientHandler.java     one connected client: read, check, act, reply
  ChatServer.java        the listening socket and the thread per client
  ServerMain.java        main(): arguments, start, shutdown hook
src/main/java/chat/client/
  ChatClient.java        connect; one thread sends typed lines, one prints received lines
  ClientMain.java        main(): arguments
src/test/java/chat/server/   one test class per class above, plus the socket tests
src/test/java/chat/client/ChatClientTest.java
```

Outside the repository: `/home/legends/asmashwan/.tools/{jdk-21,maven,m2,tmp,java-env.sh}`.

---

### Task 1: Toolchain, project skeleton, parsing and validation

**Files:**
- Create: `/home/legends/asmashwan/.tools/java-env.sh` and the folders `jdk-21`, `maven`, `m2`, `tmp` beside it
- Create: `pom.xml`, `.gitignore`
- Create: `src/main/java/chat/server/Command.java`, `src/main/java/chat/server/Validation.java`
- Test: `src/test/java/chat/server/CommandTest.java`, `src/test/java/chat/server/ValidationTest.java`

**Interfaces:**
- Produces:
  ```java
  public record Command(String verb, String rest) {
      public static Command parse(String line);   // verb upper-cased with Locale.ROOT; rest stripped; blank line gives verb ""
      public List<String> args(int limit);        // rest split on runs of whitespace into at most `limit` parts; empty list when rest is empty
  }
  public final class Validation {
      public static final int MAX_LINE_LENGTH = 1024;
      public static boolean isUsername(String s);      // 3..16 of A-Z a-z 0-9 _
      public static boolean isPassword(String s);      // 4..64 characters, none of them whitespace
      public static boolean isRoomName(String s);      // 1..20 of A-Z a-z 0-9 _ -
      public static boolean isMessageText(String s);   // 1..500 characters after strip()
      public static OptionalInt historyCount(String s); // 1..100, otherwise empty
  }
  ```

- [ ] **Step 1: Install JDK 21 and Maven into `.tools`**

```bash
T=/home/legends/asmashwan/.tools
mkdir -p $T/jdk-21 $T/maven $T/m2 $T/tmp
curl -fsSL "https://api.adoptium.net/v3/binary/latest/21/ga/linux/x64/jdk/hotspot/normal/eclipse" | tar -xz --strip-components=1 -C $T/jdk-21
curl -fsSL "https://repo.maven.apache.org/maven2/org/apache/maven/apache-maven/3.9.16/apache-maven-3.9.16-bin.tar.gz" | tar -xz --strip-components=1 -C $T/maven
cat > $T/java-env.sh <<'EOF'
# Java and Maven for the console-chat-server project. Usage: source this file.
T=/home/legends/asmashwan/.tools
export JAVA_HOME=$T/jdk-21
export PATH="$JAVA_HOME/bin:$T/maven/bin:$PATH"
export MAVEN_ARGS="-Dmaven.repo.local=$T/m2 --no-transfer-progress"
export JAVA_TOOL_OPTIONS="-Djava.io.tmpdir=$T/tmp"
EOF
```

Run: `java -version 2>&1 | grep -c 'version "21'` Expected: `1`
Run: `mvn -v | head -1` Expected: starts with `Apache Maven 3.9.16`

- [ ] **Step 2: Create `pom.xml` and `.gitignore`**

Stay on branch `build` (it was created when this plan was committed). `.gitignore`: `target/`, `*.db`, `.idea/`, `.vscode/`, `*.iml`.

`pom.xml`: groupId `chat`, artifactId `console-chat-server`, version `1.0.0`, packaging `jar`; properties `maven.compiler.release` = `21` and `project.build.sourceEncoding` = `UTF-8`; dependencies `org.xerial:sqlite-jdbc:3.54.1.0` and `org.junit.jupiter:junit-jupiter:6.1.3` (test scope); plugins `maven-compiler-plugin:3.16.0` and `maven-surefire-plugin:3.6.1`.

- [ ] **Step 3: Write the failing tests**

`CommandTest`:
```java
@Test void splitsVerbAndRest() {
    Command c = Command.parse("MSG room1 Hello all!");
    assertEquals("MSG", c.verb());
    assertEquals("room1 Hello all!", c.rest());
}
@Test void verbIsUpperCased() { assertEquals("LOGIN", Command.parse("login user1 pass1").verb()); }
@Test void toleratesExtraSpacesAndCarriageReturn() {
    Command c = Command.parse("  msg   room1   Hello   all!  \r");
    assertEquals("MSG", c.verb());
    assertEquals(List.of("room1", "Hello   all!"), c.args(2));
}
@Test void noArguments() {
    Command c = Command.parse("QUIT");
    assertEquals("", c.rest());
    assertEquals(List.of(), c.args(2));
}
@Test void blankLineHasEmptyVerb() { assertEquals("", Command.parse("   ").verb()); }
@Test void argsStopsSplittingAtLimit() {
    assertEquals(List.of("user1", "my pass"), Command.parse("REGISTER user1 my pass").args(2));
}
```

`ValidationTest` (one test method per rule; `x(n)` is a helper returning `"x".repeat(n)`):
```java
// usernames
assertTrue(Validation.isUsername("user1"));  assertTrue(Validation.isUsername("abc"));
assertTrue(Validation.isUsername(x(16)));    assertTrue(Validation.isUsername("A_b_9"));
assertFalse(Validation.isUsername("ab"));    assertFalse(Validation.isUsername(x(17)));
assertFalse(Validation.isUsername("user 1")); assertFalse(Validation.isUsername("user-1"));
assertFalse(Validation.isUsername("ئاسما")); assertFalse(Validation.isUsername(""));
// passwords: the sheet's own example must pass
assertTrue(Validation.isPassword("pass1"));  assertTrue(Validation.isPassword("abcd"));
assertTrue(Validation.isPassword(x(64)));    assertTrue(Validation.isPassword("p@ss'\";--"));
assertFalse(Validation.isPassword("abc"));   assertFalse(Validation.isPassword(x(65)));
assertFalse(Validation.isPassword("my pass")); assertFalse(Validation.isPassword("tab\there"));
// room names
assertTrue(Validation.isRoomName("room1"));  assertTrue(Validation.isRoomName("a"));
assertTrue(Validation.isRoomName("my-room_2")); assertTrue(Validation.isRoomName(x(20)));
assertFalse(Validation.isRoomName(""));      assertFalse(Validation.isRoomName(x(21)));
assertFalse(Validation.isRoomName("room 1")); assertFalse(Validation.isRoomName("room!"));
// message text
assertTrue(Validation.isMessageText("Hello all!")); assertTrue(Validation.isMessageText(x(500)));
assertTrue(Validation.isMessageText("سڵاو، چۆنی؟"));
assertFalse(Validation.isMessageText(""));   assertFalse(Validation.isMessageText("   "));
assertFalse(Validation.isMessageText(x(501)));
// history count
assertEquals(OptionalInt.of(5), Validation.historyCount("5"));
assertEquals(OptionalInt.of(1), Validation.historyCount("1"));
assertEquals(OptionalInt.of(100), Validation.historyCount("100"));
for (String bad : List.of("0", "101", "-1", "abc", "5.5", "", "5 5"))
    assertEquals(OptionalInt.empty(), Validation.historyCount(bad));
```

- [ ] **Step 4: Run to verify they fail**

Run: `mvn -q test` Expected: compilation error, `cannot find symbol` for `Command` and `Validation`.

- [ ] **Step 5: Implement `Command` and `Validation`** with the signatures above.

- [ ] **Step 6: Run to verify they pass**

Run: `mvn -q test` Expected: exit code 0, no failures.

- [ ] **Step 7: Commit** `pom.xml .gitignore src` with message `Add project skeleton, command parsing and validation rules`.

---

### Task 2: Password hashing

**Files:**
- Create: `src/main/java/chat/server/PasswordHasher.java`
- Test: `src/test/java/chat/server/PasswordHasherTest.java`

**Interfaces:**
- Produces:
  ```java
  public final class PasswordHasher {
      public static final int DEFAULT_ITERATIONS = 600_000;
      public PasswordHasher();                 // DEFAULT_ITERATIONS
      public PasswordHasher(int iterations);   // tests pass 1_000 to stay fast
      public String hash(String password);     // "pbkdf2-sha256$<iterations>$<salt base64>$<hash base64>"
      public boolean verify(String password, String stored);  // false, never an exception, when `stored` is null or malformed
  }
  ```

- [ ] **Step 1: Write the failing tests** (all with `new PasswordHasher(1_000)` unless stated)

```java
@Test void rightPasswordMatches()  { assertTrue(h.verify("pass1", h.hash("pass1"))); }
@Test void wrongPasswordFails()    { assertFalse(h.verify("pass2", h.hash("pass1"))); }
@Test void samePasswordHashesDifferently() { assertNotEquals(h.hash("pass1"), h.hash("pass1")); }
@Test void hashDoesNotContainThePassword() { assertFalse(h.hash("s3cretPw").contains("s3cretPw")); }
@Test void storedFormat() {
    String[] parts = h.hash("pass1").split("\\$");
    assertEquals(4, parts.length);
    assertEquals("pbkdf2-sha256", parts[0]);
    assertEquals("1000", parts[1]);
    assertEquals(16, Base64.getDecoder().decode(parts[2]).length);   // salt
    assertEquals(32, Base64.getDecoder().decode(parts[3]).length);   // 256-bit hash
}
@Test void iterationCountComesFromTheStoredValue() {
    assertTrue(new PasswordHasher(1_000).verify("pass1", new PasswordHasher(2_000).hash("pass1")));
}
@Test void malformedStoredValueIsJustFalse() {
    for (String bad : new String[] {null, "", "pass1", "pbkdf2-sha256$x$y$z", "a$b$c"})
        assertFalse(h.verify("pass1", bad));
}
@Test void defaultIsSixHundredThousand() { assertEquals(600_000, PasswordHasher.DEFAULT_ITERATIONS); }
```

- [ ] **Step 2: Run to verify they fail** Run: `mvn -q test -Dtest=PasswordHasherTest` Expected: compilation error.

- [ ] **Step 3: Implement `PasswordHasher`**

`SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")`, a fresh 16-byte salt from `SecureRandom` per call to `hash`, 256-bit key, `Base64.getEncoder()`. Compare with `MessageDigest.isEqual` so the time does not depend on where the bytes differ.

- [ ] **Step 4: Run to verify they pass** Run: `mvn -q test -Dtest=PasswordHasherTest` Expected: exit code 0.

- [ ] **Step 5: Commit** with message `Add PBKDF2 password hashing`.

---

### Task 3: Database, accounts and message store

**Files:**
- Create: `src/main/java/chat/server/Database.java`, `AccountService.java`, `StoredMessage.java`, `MessageStore.java`
- Test: `src/test/java/chat/server/DatabaseTest.java`, `AccountServiceTest.java`, `MessageStoreTest.java`

**Interfaces:**
- Consumes: `PasswordHasher` (Task 2).
- Produces:
  ```java
  public final class Database implements AutoCloseable {
      public Database(String file) throws SQLException;  // opens "jdbc:sqlite:" + file and creates the two tables if missing
      public Connection connection();                     // one shared connection; callers use it inside synchronized (database) { ... }
      @Override public void close();                      // safe to call twice
  }
  public final class AccountService {
      public AccountService(Database db, PasswordHasher hasher);
      public boolean register(String username, String password) throws SQLException;   // false when the name is taken
      public OptionalLong login(String username, String password) throws SQLException; // the user's id, or empty
  }
  public record StoredMessage(String room, String username, String content, long createdAt) {}
  public final class MessageStore {
      public MessageStore(Database db);
      public void save(long userId, String room, String content, long createdAt) throws SQLException;
      public List<StoredMessage> lastMessages(String room, int count) throws SQLException;  // the newest `count`, returned oldest first
  }
  ```

The two statements, exactly:
```sql
CREATE TABLE IF NOT EXISTS users(id INTEGER PRIMARY KEY AUTOINCREMENT, username TEXT, password TEXT);
CREATE TABLE IF NOT EXISTS messages(id INTEGER PRIMARY KEY AUTOINCREMENT, user_id INTEGER, room TEXT, content TEXT, created_at INTEGER);
```

- [ ] **Step 1: Write the failing tests**

Every test opens `new Database(tempDir.resolve("chat.db").toString())` with JUnit's `@TempDir` and closes it afterwards. Accounts use `new PasswordHasher(1_000)`.

`DatabaseTest`:
```java
@Test void tablesAreExactlyTheSheets() {
    assertEquals(List.of("id INTEGER", "username TEXT", "password TEXT"), columns("users"));
    assertEquals(List.of("id INTEGER", "user_id INTEGER", "room TEXT", "content TEXT", "created_at INTEGER"), columns("messages"));
    // nothing else was created: no extra table, no index
    assertEquals(Set.of("users", "messages"),
        names("SELECT name FROM sqlite_master WHERE type IN ('table','index') AND name NOT LIKE 'sqlite_%'"));
}
@Test void openingTwiceKeepsTheData()   // insert a user row, close, reopen the same file, the row is still there
```
`columns(t)` reads `PRAGMA table_info(t)` and returns `name + " " + type` per row.

`AccountServiceTest`:
```java
@Test void registerThenLogin() {
    assertTrue(accounts.register("user1", "pass1"));
    assertTrue(accounts.login("user1", "pass1").isPresent());
}
@Test void takenNameIsRefused() {
    assertTrue(accounts.register("user1", "pass1"));
    assertFalse(accounts.register("user1", "other"));
    assertEquals(1, count("SELECT COUNT(*) FROM users"));
}
@Test void wrongPasswordAndUnknownUserAreEmpty() {
    accounts.register("user1", "pass1");
    assertTrue(accounts.login("user1", "wrong").isEmpty());
    assertTrue(accounts.login("nobody", "pass1").isEmpty());
}
@Test void passwordColumnHoldsAHashNotThePassword() {
    accounts.register("user1", "pass1");
    String stored = text("SELECT password FROM users WHERE username = 'user1'");
    assertNotEquals("pass1", stored);
    assertTrue(stored.startsWith("pbkdf2-sha256$"));
}
@Test void caseMatters() {
    assertTrue(accounts.register("Asma", "pass1"));
    assertTrue(accounts.register("asma", "pass1"));
    assertTrue(accounts.login("ASMA", "pass1").isEmpty());
}
@Test void quotesInAPasswordAreJustText() {          // Review Focus 3
    assertTrue(accounts.register("user1", "x';--\""));
    assertTrue(accounts.login("user1", "x';--\"").isPresent());
    assertTrue(accounts.login("user1", "x").isEmpty());
}
@Test void sameNameAtTheSameInstantSucceedsOnce() {   // Review Focus 4
    // 20 threads released together by a CountDownLatch, each calls register("user1", "pass1")
    assertEquals(1, successes.get());
    assertEquals(1, count("SELECT COUNT(*) FROM users WHERE username = 'user1'"));
}
@Test void loginSurvivesReopeningTheFile()            // register, close, reopen, login is present
```

`MessageStoreTest` (register `user1` and `user2` first to get ids):
```java
@Test void savesAndReadsBack() {
    messages.save(id1, "room1", "Hello all!", 1000L);
    assertEquals(List.of(new StoredMessage("room1", "user1", "Hello all!", 1000L)), messages.lastMessages("room1", 5));
}
@Test void returnsTheNewestCountOldestFirst() {
    for (int i = 1; i <= 7; i++) messages.save(id1, "room1", "m" + i, i);
    assertEquals(List.of("m3", "m4", "m5", "m6", "m7"), contents(messages.lastMessages("room1", 5)));
}
@Test void roomsAreSeparate()          // one message in room1, one in room2: each room returns only its own
@Test void namesTheRightSender()       // user1 and user2 each save one: usernames come back as "user1", "user2"
@Test void unusedRoomIsEmpty()         { assertEquals(List.of(), messages.lastMessages("nowhere", 5)); }
@Test void kurdishTextComesBackUnchanged() {          // Review Focus 2
    messages.save(id1, "room1", "سڵاو، چۆنی؟", 1L);
    assertEquals("سڵاو، چۆنی؟", messages.lastMessages("room1", 1).get(0).content());
}
@Test void sqlInAMessageIsJustText() {                // Review Focus 3
    String evil = "'); DROP TABLE messages;--";
    messages.save(id1, "room1", evil, 1L);
    assertEquals(evil, messages.lastMessages("room1", 1).get(0).content());
    assertEquals(1, count("SELECT COUNT(*) FROM messages"));
}
```

- [ ] **Step 2: Run to verify they fail** Run: `mvn -q test` Expected: compilation error.

- [ ] **Step 3: Implement the four classes**

One `Connection` for the whole server. Every use of it sits inside `synchronized (database) { ... }` with a comment that many client threads share this one connection. `register` computes the hash before taking the lock (hashing is slow on purpose), then does "is the name free? insert" inside one locked block: the sheet's table has no unique rule, so this lock is what keeps names unique. `login` reads `id` and `password` inside the lock and verifies outside it. History query:

```sql
SELECT m.room, u.username, m.content, m.created_at
FROM messages m JOIN users u ON u.id = m.user_id
WHERE m.room = ? ORDER BY m.id DESC LIMIT ?
```
then reverse the list.

- [ ] **Step 4: Run to verify they pass, and check for driver noise**

Run: `mvn -q test` Expected: exit code 0.
Run: `mvn test 2>&1 | grep -c SLF4J` Expected: `0`. If not 0, add `org.slf4j:slf4j-nop:1.7.36` with runtime scope and run again.
Run: `ls /tmp | grep -ci sqlite` Expected: `0` (the driver's native library was unpacked under `.tools/tmp`, not `/tmp`).

- [ ] **Step 5: Commit** with message `Add SQLite database, account service and message store`.

---

### Task 4: Rooms and message formatting

**Files:**
- Create: `src/main/java/chat/server/Recipient.java`, `Rooms.java`, `MessageFormatter.java`
- Test: `src/test/java/chat/server/RoomsTest.java`, `MessageFormatterTest.java`

**Interfaces:**
- Consumes: `StoredMessage` (Task 3).
- Produces:
  ```java
  public interface Recipient { void send(String line); }   // must not throw
  public final class Rooms {
      public boolean join(String room, Recipient who);        // false when already in that room
      public boolean isMember(String room, Recipient who);
      public List<String> leaveAll(Recipient who);            // the rooms it was in, sorted; a room with nobody left is forgotten
      public void send(String room, String line);             // to everyone in the room
      public void sendToOthers(String room, String line, Recipient except);
  }
  public final class MessageFormatter {
      public static final String HISTORY_END = "--- end ---";
      public MessageFormatter(ZoneId zone);
      public String live(String room, String username, String content, long createdAt);  // "[room1] 14:05 user1: Hello all!"
      public String history(StoredMessage m);                                             // "[room1] 2026-12-05 14:05 user1: Hello all!"
      public String historyHeader(String room, int count);                                // "--- room1: last 1 messages ---"
  }
  ```

- [ ] **Step 1: Write the failing tests**

`RoomsTest` (a recipient is a lambda adding to a `List<String>`):
```java
@Test void joinTwiceIsFalseTheSecondTime() { assertTrue(rooms.join("room1", a)); assertFalse(rooms.join("room1", a)); }
@Test void sendReachesMembersOnly() {
    rooms.join("room1", a); rooms.join("room1", b); rooms.join("room2", c);
    rooms.send("room1", "hi");
    assertEquals(List.of("hi"), aLines); assertEquals(List.of("hi"), bLines); assertEquals(List.of(), cLines);
}
@Test void sendToOthersSkipsOne() {
    rooms.join("room1", a); rooms.join("room1", b);
    rooms.sendToOthers("room1", "note", a);
    assertEquals(List.of(), aLines); assertEquals(List.of("note"), bLines);
}
@Test void leaveAllReturnsTheRoomsSortedAndStopsDelivery() {
    rooms.join("zebra", a); rooms.join("apple", a);
    assertEquals(List.of("apple", "zebra"), rooms.leaveAll(a));
    rooms.send("apple", "hi");
    assertEquals(List.of(), aLines);
    assertFalse(rooms.isMember("apple", a));
    assertEquals(List.of(), rooms.leaveAll(a));
}
@Test void sendingToAnUnknownRoomDoesNothing() { rooms.send("nowhere", "hi"); }
@Test void joiningAndSendingAtTheSameTimeIsSafe()
    // 8 threads: 4 join and leave 500 times each, 4 call send 500 times each; no exception is thrown
```

`MessageFormatterTest` (`at` = `ZonedDateTime.of(2026, 12, 5, 14, 5, 30, 0, ZoneOffset.UTC).toInstant().toEpochMilli()`):
```java
MessageFormatter utc = new MessageFormatter(ZoneOffset.UTC);
assertEquals("[room1] 14:05 user1: Hello all!", utc.live("room1", "user1", "Hello all!", at));
assertEquals("[room1] 2026-12-05 14:05 user1: Hello all!", utc.history(new StoredMessage("room1", "user1", "Hello all!", at)));
assertEquals("--- room1: last 1 messages ---", utc.historyHeader("room1", 1));
assertEquals("--- end ---", MessageFormatter.HISTORY_END);
// the zone is applied
assertEquals("[room1] 17:05 user1: hi", new MessageFormatter(ZoneId.of("Asia/Baghdad")).live("room1", "user1", "hi", at));
```

- [ ] **Step 2: Run to verify they fail** Run: `mvn -q test` Expected: compilation error.

- [ ] **Step 3: Implement**

`Rooms` keeps a plain `HashMap<String, Set<Recipient>>` behind `synchronized` methods. `send` and `sendToOthers` copy the member set while holding the lock and do the actual sending after releasing it, so one slow client cannot block people joining; say so in a comment.

- [ ] **Step 4: Run to verify they pass** Run: `mvn -q test` Expected: exit code 0.

- [ ] **Step 5: Commit** with message `Add rooms and message formatting`.

---

### Task 5: The server over sockets: connect, REGISTER, LOGIN, QUIT

**Files:**
- Create: `src/main/java/chat/server/Replies.java`, `ServerLog.java`, `ClientHandler.java`, `ChatServer.java`
- Test: `src/test/java/chat/server/TestClient.java`, `ServerTestBase.java`, `AccountsOverSocketTest.java`

**Interfaces:**
- Consumes: `Command`, `Validation`, `AccountService`, `MessageStore`, `Rooms`, `MessageFormatter`, `Recipient`.
- Produces:
  ```java
  public final class ChatServer implements AutoCloseable {
      public ChatServer(int port, AccountService accounts, MessageStore messages);  // port 0 = any free port
      public void start() throws IOException;  // binds and starts the accept thread, then returns; throws when the port is taken
      public int port();                       // the real port after start()
      @Override public void close();           // sends SHUTTING_DOWN to every client, closes all sockets, waits for the threads; safe to call twice
  }
  final class ClientHandler implements Runnable, Recipient {
      // run(): send WELCOME, then loop: read a line, handle(Command), until QUIT or the socket ends; cleanup() in finally
      // handle(Command): a switch on verb(); Task 6 adds the JOIN, MSG and HISTORY cases
      // send(String) and sendBlock(List<String>): synchronized on this client, so lines from different threads never mix
      // cleanup(): Task 6 adds leaving the rooms here
  }
  final class ServerLog { static void log(String message); }  // prints "yyyy-MM-dd HH:mm:ss " + message on System.out
  final class Replies { /* the table of exact texts in Global Constraints */ }
  ```
- Test helpers, used by Tasks 5, 6 and 7:
  ```java
  public final class TestClient implements AutoCloseable {   // a raw socket, UTF-8, 5 s read timeout
      public TestClient(int port);                 // connects to 127.0.0.1 and reads away the WELCOME line
      public void send(String line);               // writes line + "\n"
      public void sendRaw(String text);            // writes exactly `text`
      public String read();                        // the next line, or null at end of stream; fails the test after 5 s
      public void expect(String exact);            // assertEquals(exact, read())
      public void expectMatch(String regex);
      public void loginAs(String name);            // REGISTER name pass1, LOGIN name pass1, checks both replies
  }
  public abstract class ServerTestBase {    // @BeforeEach: temp database, new PasswordHasher(1_000), server on port 0, start()
      protected ChatServer server; protected Database db; protected Path dbFile;
      protected AccountService accounts; protected MessageStore messages;
      protected TestClient connect();       // closed automatically in @AfterEach, then the server and the database
      protected void restartServer();       // close server and database, open both again on the same file
      protected long count(String sql);     // the single number a query returns
  }
  ```
  Every socket test class carries `@Timeout(30)`.

- [ ] **Step 1: Write the failing tests** (`AccountsOverSocketTest extends ServerTestBase`)

```java
@Test void welcomeIsTheFirstLine()   // a plain Socket: first line equals Replies.WELCOME
@Test void registerLoginQuit() {
    c.send("REGISTER user1 pass1"); c.expect("OK Registered user1. Now log in.");
    c.send("LOGIN user1 pass1");    c.expect("OK Logged in as user1");
    c.send("QUIT");                 c.expect("OK Bye");
    assertNull(c.read());           // the server closed the connection
}
@Test void registeringDoesNotLogIn() { c.send("REGISTER user1 pass1"); c.read(); c.send("JOIN room1"); c.expect("ERR Log in first"); }
@Test void takenName()      // second REGISTER user1 -> "ERR Username already taken"
@Test void badUsername()    { c.send("REGISTER ab pass1");    c.expect("ERR Username must be 3 to 16 letters, digits or underscore"); }
@Test void badPassword()    { c.send("REGISTER user1 abc");   c.expect("ERR Password must be 4 to 64 characters without spaces"); }
@Test void passwordWithASpaceIsRefused() { c.send("REGISTER user1 my pass"); c.expect("ERR Password must be 4 to 64 characters without spaces"); }
@Test void usage() {
    c.send("REGISTER user1"); c.expect("ERR Usage: REGISTER <username> <password>");
    c.send("REGISTER");       c.expect("ERR Usage: REGISTER <username> <password>");
    c.send("LOGIN user1");    c.expect("ERR Usage: LOGIN <username> <password>");
}
@Test void wrongPasswordAndUnknownUserLookTheSame() {
    c.send("REGISTER user1 pass1"); c.read();
    c.send("LOGIN user1 wrong");  c.expect("ERR Wrong username or password");
    c.send("LOGIN nobody pass1"); c.expect("ERR Wrong username or password");
}
@Test void alreadyLoggedIn() {
    c.loginAs("user1");
    c.send("LOGIN user1 pass1");    c.expect("ERR Already logged in as user1");
    c.send("REGISTER user2 pass2"); c.expect("ERR Already logged in as user1");
}
@Test void sameAccountOnTwoConnections()   // both connections get "OK Logged in as user1"
@Test void everythingElseNeedsLogin() {
    for (String line : List.of("JOIN room1", "MSG room1 hi", "HISTORY room1 5")) { c.send(line); c.expect("ERR Log in first"); }
}
@Test void unknownVerb() { c.send("HELLO"); c.expect("ERR Unknown command. Commands: REGISTER LOGIN JOIN MSG HISTORY QUIT"); }
@Test void telnetStyleTyping() {                       // Review Focus 1
    c.sendRaw("register user1 pass1\r\n");       c.expect("OK Registered user1. Now log in.");
    c.sendRaw("  LoGiN   user1   pass1  \r\n");  c.expect("OK Logged in as user1");
    c.sendRaw("quit\r\n");                       c.expect("OK Bye");
}
@Test void blankLinesAreIgnored() { c.send(""); c.send("   "); c.send("QUIT"); c.expect("OK Bye"); }
@Test void tooLongLineIsRefusedAndTheConnectionSurvives() {
    c.send("MSG room1 " + "x".repeat(1015));   // 1025 characters
    c.expect("ERR Line too long (max 1024 characters)");
    c.send("QUIT"); c.expect("OK Bye");
}
@Test void theLogNeverShowsAPassword()
    // swap System.out for a buffer, REGISTER and LOGIN user1 with password "s3cretPw", one wrong LOGIN with "wr0ngPw"; restore System.out
    // the buffer contains "user1", and contains neither "s3cretPw" nor "wr0ngPw"
@Test void aDatabaseErrorIsReportedAndTheConnectionStays() {
    db.close();                                        // every query now fails
    c.send("LOGIN user1 pass1"); c.expect("ERR Server error, try again");
    c.send("QUIT");              c.expect("OK Bye");
}
@Test void aSecondServerOnTheSamePortCannotStart() {   // Review Focus 5
    ChatServer second = new ChatServer(server.port(), accounts, messages);
    assertThrows(IOException.class, second::start);
}
@Test void closingTheServerTellsClientsAndFreesThePort() {
    int port = server.port();
    server.close();
    c.expect("* Server is shutting down");
    assertNull(c.read());
    assertThrows(IOException.class, () -> new Socket("127.0.0.1", port).close());
}
```

- [ ] **Step 2: Run to verify they fail** Run: `mvn -q test` Expected: compilation error.

- [ ] **Step 3: Implement `Replies`, `ServerLog`, `ClientHandler`, `ChatServer`**

- One plain `Thread` per client, named `client-<n>`, started by the accept loop. Comment: the sheet asks for a separate thread per client.
- The server keeps the live handlers in a thread-safe set so `close()` can reach them. A handler removes itself in `cleanup()`.
- Reader and writer are built with `StandardCharsets.UTF_8`. The writer is a `BufferedWriter`, flushed after every line or block. When a write fails, the handler closes its own socket; `send` never throws.
- A line longer than `Validation.MAX_LINE_LENGTH` gets `TOO_LONG` before any parsing. A blank line gets no reply.
- A `SQLException` in any command: reply `SERVER_ERROR`, log the exception, keep the connection.
- Log, never with a password: connection opened and closed with the remote address, `registered <name>`, `login ok <name>`, `login failed <name>`, server start and stop, errors.
- `ChatServer` builds its own `Rooms` and a `MessageFormatter(ZoneId.systemDefault())`.

- [ ] **Step 4: Run to verify they pass** Run: `mvn -q test` Expected: exit code 0.

- [ ] **Step 5: Commit** with message `Add chat server with register, login and quit over TCP`.

---

### Task 6: Rooms over sockets: JOIN, MSG, HISTORY, notices, disconnects, load

**Files:**
- Modify: `src/main/java/chat/server/ClientHandler.java` (the `JOIN`, `MSG`, `HISTORY` cases, and leaving rooms in `cleanup()`)
- Test: `src/test/java/chat/server/SheetExampleTest.java`, `RoomsOverSocketTest.java`, `LoadAndRestartTest.java`

**Interfaces:**
- Consumes: everything from Tasks 1 to 5, and the helpers `TestClient`, `ServerTestBase`.
- Produces: no new public names.

Regex helpers in the tests: `LIVE = "\\[%s\\] \\d\\d:\\d\\d %s: %s"` and `OLD = "\\[%s\\] \\d{4}-\\d\\d-\\d\\d \\d\\d:\\d\\d %s: %s"`, filled with room, user and `Pattern.quote(text)`.

- [ ] **Step 1: Write the failing tests**

`SheetExampleTest`:
```java
@Test void theSixLinesFromTheSheetWorkExactlyAsWritten() {
    c.send("REGISTER user1 pass1"); c.expect("OK Registered user1. Now log in.");
    c.send("LOGIN user1 pass1");    c.expect("OK Logged in as user1");
    c.send("JOIN room1");           c.expect("OK Joined room1");
    c.send("MSG room1 Hello all!"); c.expectMatch(live("room1", "user1", "Hello all!"));
    c.send("HISTORY room1 5");
    c.expect("--- room1: last 1 messages ---");
    c.expectMatch(old("room1", "user1", "Hello all!"));
    c.expect("--- end ---");
    c.send("QUIT");                 c.expect("OK Bye");
    assertNull(c.read());
}
```

`RoomsOverSocketTest` (`a`, `b`, `d` are clients logged in as `user1`, `user2`, `user3`):
```java
@Test void joinTwice()          { a.send("JOIN room1"); a.expect("OK Joined room1"); a.send("JOIN room1"); a.expect("OK Already in room1"); }
@Test void badRoomNameAndUsage() {
    a.send("JOIN room!"); a.expect("ERR Room name must be 1 to 20 letters, digits, underscore or dash");
    a.send("JOIN");       a.expect("ERR Usage: JOIN <room>");
    a.send("JOIN a b");   a.expect("ERR Room name must be 1 to 20 letters, digits, underscore or dash");
}
@Test void othersSeeTheJoinNotice() {
    a.send("JOIN room1"); a.expect("OK Joined room1");
    b.send("JOIN room1"); b.expect("OK Joined room1");
    a.expect("* user2 joined room1");
}
@Test void everyoneInTheRoomGetsTheMessageIncludingTheSender() {
    // a and b in room1 (a has read the join notice)
    a.send("MSG room1 Hello all!");
    a.expectMatch(live("room1", "user1", "Hello all!"));
    b.expectMatch(live("room1", "user1", "Hello all!"));
}
@Test void peopleInOtherRoomsGetNothing() {
    // a in room1, d in room2
    a.send("MSG room1 secret"); a.read();
    d.send("MSG room2 mine");
    d.expectMatch(live("room2", "user3", "mine"));    // d's next line is its own message, not a's
}
@Test void msgAndHistoryNeedJoin() {
    a.send("MSG room1 hi");    a.expect("ERR Join room1 first");
    a.send("HISTORY room1 5"); a.expect("ERR Join room1 first");
}
@Test void oneConnectionInTwoRooms() {
    // a joins room1 and room2; b joins room1; d joins room2
    b.send("MSG room1 one"); a.expectMatch(live("room1", "user2", "one"));
    d.send("MSG room2 two"); a.expectMatch(live("room2", "user3", "two"));
}
@Test void msgUsageAndLength() {
    a.send("JOIN room1"); a.read();
    a.send("MSG room1");  a.expect("ERR Usage: MSG <room> <text>");
    a.send("MSG");        a.expect("ERR Usage: MSG <room> <text>");
    a.send("MSG room1 " + "x".repeat(501)); a.expect("ERR Message must be 1 to 500 characters");
    a.send("MSG room1 " + "x".repeat(500)); a.expectMatch(live("room1", "user1", "x".repeat(500)));
}
@Test void theTextKeepsItsInnerSpaces() { /* joined */ a.send("MSG room1   two  spaces  "); a.expectMatch(live("room1", "user1", "two  spaces")); }
@Test void historyGivesTheNewestCountOldestFirst() {
    // a joined; sends m1..m7 and reads the seven echoes
    a.send("HISTORY room1 5");
    a.expect("--- room1: last 5 messages ---");
    for (int i = 3; i <= 7; i++) a.expectMatch(old("room1", "user1", "m" + i));
    a.expect("--- end ---");
}
@Test void historyWithoutACountMeansTen()   // 12 sent; "HISTORY room1" -> header "--- room1: last 10 messages ---", m3..m12, end
@Test void badHistoryCountAndUsage() {
    a.send("JOIN room1"); a.read();
    for (String bad : List.of("0", "101", "abc", "-1")) { a.send("HISTORY room1 " + bad); a.expect("ERR Count must be a number from 1 to 100"); }
    a.send("HISTORY");          a.expect("ERR Usage: HISTORY <room> [count]");
    a.send("HISTORY room1 5 6"); a.expect("ERR Count must be a number from 1 to 100");
}
@Test void historyOfAQuietRoomIsAnEmptyBlock() { /* joined */ a.send("HISTORY room1 5"); a.expect("--- room1: last 0 messages ---"); a.expect("--- end ---"); }
@Test void historyIsSeenByALaterJoiner()     // a sends in room1; b joins afterwards; b's HISTORY shows a's message
@Test void kurdishTextLiveAndInHistory() {             // Review Focus 2
    a.send("MSG room1 سڵاو، چۆنی؟"); a.expectMatch(live("room1", "user1", "سڵاو، چۆنی؟"));
    a.send("HISTORY room1 1"); a.read(); a.expectMatch(old("room1", "user1", "سڵاو، چۆنی؟"));
}
@Test void sqlInAMessageIsJustText() {                 // Review Focus 3
    a.send("MSG room1 '); DROP TABLE messages;--"); a.expectMatch(live("room1", "user1", "'); DROP TABLE messages;--"));
    a.send("MSG room1 still here");                 a.expectMatch(live("room1", "user1", "still here"));
}
@Test void theRowHasTheSendersIdAndTheTimeInMilliseconds() {
    long before = System.currentTimeMillis();
    a.send("MSG room1 Hello all!"); a.read();
    long after = System.currentTimeMillis();
    assertEquals(count("SELECT id FROM users WHERE username = 'user1'"), count("SELECT user_id FROM messages"));
    long createdAt = count("SELECT created_at FROM messages");
    assertTrue(before <= createdAt && createdAt <= after);
}
@Test void quitGivesALeaveNotice()      { /* a, b in room1 */ b.send("QUIT"); a.expect("* user2 left room1"); }
@Test void aSuddenDisconnectGivesALeaveNoticeAndTheRoomKeepsWorking() {
    // a, b in room1
    b.close();                            // no QUIT
    a.expect("* user2 left room1");
    a.send("MSG room1 still works"); a.expectMatch(live("room1", "user1", "still works"));
}
@Test void aHistoryBlockIsNeverInterrupted()
    // a and b in room1 with 20 messages saved. b sends 200 more as fast as it can from another thread
    // while a asks "HISTORY room1 20" 30 times. Reading a's stream: every line between a header and
    // "--- end ---" matches the OLD pattern (it has a date); none matches LIVE.
```

`LoadAndRestartTest`:
```java
@Test void tenClientsSendTwentyMessagesEachAtTheSameMoment() {
    // 10 clients logged in as u0..u9, all in room1, all join notices read away.
    // A CountDownLatch releases 10 sender threads together; each sends 20 lines "MSG room1 u<i>-<n>".
    // Every client then reads until it has seen 200 lines matching "[room1] ..." ; each of the 200 texts appears exactly once per client.
    assertEquals(200, count("SELECT COUNT(*) FROM messages"));
}
@Test void accountsAndHistorySurviveARestart() {
    a.loginAs("user1"); a.send("JOIN room1"); a.read(); a.send("MSG room1 before"); a.read();
    restartServer();
    TestClient c = connect();
    c.send("LOGIN user1 pass1"); c.expect("OK Logged in as user1");
    c.send("JOIN room1"); c.read();
    c.send("HISTORY room1 5"); c.expect("--- room1: last 1 messages ---"); c.expectMatch(old("room1", "user1", "before")); c.expect("--- end ---");
}
```

- [ ] **Step 2: Run to verify they fail** Run: `mvn -q test` Expected: the new tests fail with `ERR Unknown command...` where `OK Joined room1` was expected.

- [ ] **Step 3: Implement the three cases and the room cleanup in `ClientHandler`**

- `MSG`: check the order usage, room name, membership, text. Then `createdAt = System.currentTimeMillis()`, save, then `rooms.send(room, formatter.live(...))`. Save first: if saving throws, nothing is sent.
- `HISTORY`: with one argument the count is 10. Build header, lines and `HISTORY_END` into one list and pass it to `sendBlock`.
- `JOIN`: on a new join, reply `joined(room)` to the caller and `joinedNotice` to the others with `rooms.sendToOthers`. Log `<name> joined <room>`.
- `cleanup()`: `rooms.leaveAll(this)`, then a `leftNotice` to each of those rooms. It runs for `QUIT`, for a lost connection and for a server shutdown.

- [ ] **Step 4: Run to verify they pass** Run: `mvn -q test` Expected: exit code 0. Run it three times in a row; all three pass (the load test must not be flaky).

- [ ] **Step 5: Commit** with message `Add rooms, messages and history over TCP`.

---

### Task 7: The two runnable programs

**Files:**
- Create: `src/main/java/chat/server/ServerMain.java`, `src/main/java/chat/client/ChatClient.java`, `src/main/java/chat/client/ClientMain.java`
- Modify: `pom.xml` (add `maven-shade-plugin`)
- Test: `src/test/java/chat/server/ServerMainTest.java`, `src/test/java/chat/client/ChatClientTest.java`

**Interfaces:**
- Consumes: `ChatServer`, `Database`, `AccountService`, `MessageStore`, `PasswordHasher`, `ServerLog`.
- Produces:
  ```java
  public final class ServerMain {
      public static final int DEFAULT_PORT = 5050;
      public static final String DEFAULT_DATABASE = "chat.db";
      public static void main(String[] args);          // [port] [database-file]
      static OptionalInt parsePort(String s);          // 1..65535, otherwise empty
  }
  public final class ChatClient {
      public ChatClient(String host, int port, BufferedReader keyboard, PrintStream out);
      public int run();   // 0 once the server has closed the connection; 1 when it cannot connect
  }
  public final class ClientMain { public static void main(String[] args); }  // [host] [port]; defaults "localhost" and 5050
  ```

Exact texts:
- Server start: `Chat server listening on port 5050, database chat.db` (through `ServerLog`).
- `Port must be a number from 1 to 65535` (server and client), exit code 1.
- `Cannot open database <file>: <reason>`, exit code 1.
- `Cannot listen on port <port>: <reason>`, exit code 1.
- `Cannot connect to <host>:<port>: <reason>`, exit code 1.
- `Disconnected from server.` when the server closes the connection.

- [ ] **Step 1: Write the failing tests**

`ServerMainTest`:
```java
assertEquals(OptionalInt.of(5050), ServerMain.parsePort("5050"));
assertEquals(OptionalInt.of(1), ServerMain.parsePort("1"));
assertEquals(OptionalInt.of(65535), ServerMain.parsePort("65535"));
for (String bad : List.of("0", "65536", "-1", "abc", "", "50 50"))
    assertEquals(OptionalInt.empty(), ServerMain.parsePort(bad));
assertEquals(5050, ServerMain.DEFAULT_PORT);
assertEquals("chat.db", ServerMain.DEFAULT_DATABASE);
```

`ChatClientTest extends chat.server.ServerTestBase`. `run(script)` builds a `ChatClient("127.0.0.1", server.port(), new BufferedReader(new StringReader(script)), printStreamIntoBuffer)`, calls `run()` and returns the printed lines:
```java
@Test void aScriptedSessionPrintsExactlyWhatTheServerSends() {
    List<String> out = run("REGISTER user1 pass1\nLOGIN user1 pass1\nJOIN room1\nMSG room1 Hello all!\nQUIT\n");
    assertEquals(7, out.size());
    assertEquals("OK Welcome. Commands: REGISTER LOGIN JOIN MSG HISTORY QUIT", out.get(0));
    assertEquals("OK Registered user1. Now log in.", out.get(1));
    assertEquals("OK Logged in as user1", out.get(2));
    assertEquals("OK Joined room1", out.get(3));
    assertTrue(out.get(4).matches("\\[room1\\] \\d\\d:\\d\\d user1: Hello all!"));
    assertEquals("OK Bye", out.get(5));
    assertEquals("Disconnected from server.", out.get(6));
    assertEquals(0, exitCode);
}
@Test void endOfInputWithoutQuitStillShowsTheAnswers() {
    List<String> out = run("LOGIN nobody pass1\n");       // the script ends without QUIT
    assertEquals(List.of("OK Welcome. Commands: REGISTER LOGIN JOIN MSG HISTORY QUIT",
                         "ERR Wrong username or password", "Disconnected from server."), out);
}
@Test void kurdishTextGoesThroughTheClient()             // Review Focus 2: MSG with "سڵاو" comes back in the output
@Test void cannotConnect() {                             // Review Focus 5
    int free = server.port(); server.close();
    // run against the now closed port: exit code 1, one output line starting "Cannot connect to 127.0.0.1:" + free
}
```

- [ ] **Step 2: Run to verify they fail** Run: `mvn -q test` Expected: compilation error.

- [ ] **Step 3: Implement `ChatClient`, `ClientMain`, `ServerMain`**

- `ChatClient.run()`: connect; start a daemon thread that reads `keyboard` line by line and writes each line plus `\n` to the socket in UTF-8, and at end of input calls `socket.shutdownOutput()` so the server still gets to answer. The calling thread prints every line from the server to `out`, and when the stream ends prints `Disconnected from server.` and returns 0. Comment why the keyboard thread is a daemon: a blocked keyboard read must not keep the program alive after the server has gone.
- `ClientMain`: the keyboard reader uses the console's charset (`System.console().charset()` when there is a console, otherwise the default charset). `System.exit(run())`.
- `ServerMain`: parse arguments, open the database, start the server, log the start line, and register a shutdown hook that closes the server and then the database and logs `Server stopped`. Each failure prints its one line to `System.err` and exits with 1. No stack trace reaches the user.

- [ ] **Step 4: Run to verify they pass** Run: `mvn -q test` Expected: exit code 0.

- [ ] **Step 5: Add the shade plugin and build the jars**

Two executions of `maven-shade-plugin:3.6.2` in phase `package`, each with `<outputFile>` so the normal jar is left alone, `createDependencyReducedPom` = `false`, and a filter dropping `META-INF/*.SF`, `META-INF/*.DSA`, `META-INF/*.RSA`:
- `server-jar`: `${project.build.directory}/chat-server.jar`, main class `chat.server.ServerMain`.
- `client-jar`: `${project.build.directory}/chat-client.jar`, main class `chat.client.ClientMain`, with `org.xerial:sqlite-jdbc` excluded from the artifact set and only `chat/client/**` taken from the project itself.

Run: `mvn -q clean package && ls target/chat-server.jar target/chat-client.jar` Expected: both paths listed.
Run: `unzip -l target/chat-client.jar | grep -c -i -E "sqlite|chat/server"` Expected: `0`

- [ ] **Step 6: Run the real programs**

In a scratch folder under `/home/legends/asmashwan/.tools/tmp/run1` (so `chat.db` lands there):
```bash
java -jar $P/target/chat-server.jar 5051 > server.log 2>&1 &
sleep 2
printf 'REGISTER user1 pass1\nLOGIN user1 pass1\nJOIN room1\nMSG room1 Hello all!\nHISTORY room1 5\nQUIT\n' | java -jar $P/target/chat-client.jar localhost 5051
```
Expected output, with the current time in place of the digits:
```
OK Welcome. Commands: REGISTER LOGIN JOIN MSG HISTORY QUIT
OK Registered user1. Now log in.
OK Logged in as user1
OK Joined room1
[room1] 14:05 user1: Hello all!
--- room1: last 1 messages ---
[room1] 2026-12-05 14:05 user1: Hello all!
--- end ---
OK Bye
Disconnected from server.
```
Then, each must print exactly one line and give exit code 1 (Review Focus 5):
- `java -jar $P/target/chat-server.jar 5051` while the first is running: `Cannot listen on port 5051: ...`
- `java -jar $P/target/chat-server.jar abc`: `Port must be a number from 1 to 65535`
- `java -jar $P/target/chat-server.jar 5052 /no/such/folder/chat.db`: `Cannot open database /no/such/folder/chat.db: ...`
- `java -jar $P/target/chat-client.jar localhost 5999`: `Cannot connect to localhost:5999: ...`

Finally `kill` the server (SIGTERM) and check `server.log`: it ends with `Server stopped`, contains `registered user1` and `login ok user1`, and does not contain `pass1`.
(Ignore the `Picked up JAVA_TOOL_OPTIONS` line: it comes from the container's environment file, not from the program.)

- [ ] **Step 7: Commit** with message `Add server and client programs and the two runnable jars`.

---

### Task 8: README and the final check by eye

**Files:**
- Create: `README.md`

- [ ] **Step 1: Write `README.md`**, for Asma and her teacher, in plain English. Sections, in this order:
  1. What it is: two sentences, then the assignment text from the spec's section 1.
  2. What you need: JDK 21 and Maven, with the two commands that check them (`java -version`, `mvn -v`).
  3. Build: `mvn clean package`, and where the two jars appear.
  4. Run: the server command and the client command with their optional arguments and defaults; the same commands work on Windows, macOS and Linux. How to stop the server (Ctrl+C). A note that another port can be given if 5050 is busy.
  5. Commands: a table of the six verbs with one example each, then the two-terminal session from the spec's section 8.2.
  6. How the requirements are met: a table from each line of the sheet to the class that does it (`ChatServer` and `ClientHandler` for TCP and threads, `AccountService` and `PasswordHasher` for authentication, `Rooms` for rooms, `MessageStore` for history and chat logs, `Database` for JDBC and the schema).
  7. How it works: a short walk through one `MSG` from keyboard to every screen, naming the threads and the two locks.
  8. Tests: `mvn test`, and one line on what the test groups cover.
  9. Known limitations: the five from the spec's section 9, plus that the password is visible while typing.
  10. Choices where the sheet is silent: the list from the spec's section 11.

- [ ] **Step 2: Full build from clean**

Run: `mvn -q clean verify` Expected: exit code 0.
Run: `mvn clean verify 2>&1 | grep -E "Tests run:.*Fail" | tail -1` Expected: `Failures: 0, Errors: 0, Skipped: 0`.

- [ ] **Step 3: Two real clients, checked by eye**

Start the server jar on port 5051 in a fresh scratch folder. Run two client jars at the same time, each fed by a script with pauses (`(echo ...; sleep 1; echo ...) | java -jar chat-client.jar localhost 5051`), so that user1 joins room1, user2 joins room1, each sends one message, user1 asks for history and quits, user2 quits. Compare both outputs with the spec's section 8.2: user1 sees `* user2 joined room1`, both see both messages, user2 sees `* user1 left room1`.

Then prove a client that is not ours works (the teacher may use telnet): open a raw TCP connection from bash (`exec 3<>/dev/tcp/127.0.0.1/5051`), send `LOGIN user1 pass1` with `\r\n`, and read `OK Logged in as user1`.

Stop the server, start it again in the same folder, and confirm through a client that `LOGIN user1 pass1`, `JOIN room1`, `HISTORY room1 10` still lists the messages from before the restart.

- [ ] **Step 4: Housekeeping**

Run: `git status --short` Expected: only `README.md` new; no `target/`, no `*.db`.
Run: `ls /tmp | grep -ci sqlite` Expected: `0`.
Run: `grep -rn "System.out.println\|printStackTrace" src/main/java | grep -v ServerLog.java | grep -v ChatClient.java` Expected: no output (all server output goes through `ServerLog`).

- [ ] **Step 5: Commit** with message `Add README`.
