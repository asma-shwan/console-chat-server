# Console Chat Server with Accounts: Design

Date: 2026-12-05
Owner: Asma Shwan
Status: approved by Asma on 2026-12-05 ("go ahead, think of it as we agree, do what is good")

This replaces an earlier design written the same day, before the teacher's
assignment sheet was available. Asma asked to drop that design and start
again from the sheet. Nothing from the earlier design applies unless it is
written here.

## 1. The assignment

The teacher's sheet, word for word. It is the source of truth.

> **Project 2: Console Chat Server with Accounts**
>
> **Objective:** Implement a multi-client chat system with user registration,
> login, and chat room functionality using sockets and JDBC.
>
> **Description:** Users register and log in to chat rooms. Messages and
> accounts are stored in a database. Server handles each client on a separate
> thread.
>
> **Functional Requirements:**
> 1. TCP-based multi-client chat server
> 2. User authentication (register/login)
> 3. Join rooms, send messages, get history
> 4. Store chat logs in database
>
> **Database Schema:**
>
>     CREATE TABLE users(id INTEGER PRIMARY KEY AUTOINCREMENT, username TEXT, password TEXT);
>     CREATE TABLE messages(id INTEGER PRIMARY KEY AUTOINCREMENT, user_id INTEGER, room TEXT, content TEXT, created_at INTEGER);
>
> **Protocol Example:**
>
>     REGISTER user1 pass1
>     LOGIN user1 pass1
>     JOIN room1
>     MSG room1 Hello all!
>     HISTORY room1 5
>     QUIT

## 2. Intent

Build what the sheet asks for, in a way Asma can read and explain to her
teacher. It is a university assignment, so it will be judged against the
sheet.

Three rules follow from that:

- The six protocol lines in the sheet work exactly as written, whether typed
  by hand in `telnet` or `nc`, or in our own client.
- The two tables have exactly the columns the sheet gives.
- Where the sheet is silent, pick the simplest behaviour that does not
  contradict it, and never one that could make the teacher's own test fail.

## 3. Goals

Each one maps to the sheet:

| Sheet | What is built |
|---|---|
| TCP-based multi-client chat server | A Java server on a TCP port. Many clients connected at once. |
| Each client on a separate thread | One thread per connected client. |
| Register / login | `REGISTER` and `LOGIN`. Accounts stored in the database. |
| Join rooms | `JOIN`. Any number of rooms; a room appears when someone joins it. |
| Send messages | `MSG`. Everyone in that room receives it. |
| Get history | `HISTORY`. The last N messages of a room, from the database. |
| Store chat logs in database | Every message is saved in `messages`. |
| Sockets and JDBC | `java.net` sockets; JDBC with the SQLite driver. |

One thing is added that the sheet does not list: a small Java console client
(see Approaches). The server does not depend on it.

## 4. Non-goals

Not in the sheet, so not built:

- Private messages.
- A list of online users, a list of rooms.
- A logout command, a leave-room command. You leave by `QUIT` or by closing.
- Stopping one account from being logged in twice. The sheet does not forbid
  it, and refusing could break a teacher's test that reuses `user1`.
- Hidden password typing. The password is part of the command line, as the
  sheet shows.
- Admin roles, encryption of the traffic (TLS), a graphical client,
  automatic reconnect, changing a password.

Asma can ask for any of these as an extra later. Each would be a new command
or rule on top of the sheet.

## 5. Anti-goals

The project fails, even if it works, when any of these is true:

- A line from the sheet's protocol example is refused or needs different
  typing.
- The tables differ from the sheet's schema (other column names, extra
  columns, missing columns).
- It uses frameworks or heavy libraries (Spring, Netty, an ORM, a JSON
  library, a terminal UI library). The only runtime dependency is the SQLite
  JDBC driver, plus whatever small thing silences that driver's logging
  warning.
- The code is too clever to explain. Prefer plain classes, clear names and
  short methods. Where a threading decision is made, a short comment says why.
- A plain-text password is stored in the database or printed in the server
  log.

## 6. Constraints

From the sheet:

- TCP sockets, JDBC, one thread per client, the schema, the protocol lines.
- The schema uses `AUTOINCREMENT`, which is SQLite syntax, so the database is
  SQLite.

From Asma (the sheet says nothing about these):

- Java 21 and Maven.
- She runs it on her own computer: one server and several clients.

From the environment:

- The work is done inside the container `asmashwan-dev` on the shared server,
  in `/home/legends/asmashwan/console-chat-server`. These files can only be
  reached from inside that container (`docker exec asmashwan-dev ...`).
- The container is Debian 12, x64, user `node`, no root and no `sudo`. It has
  internet access. It has no Java and no Maven.
- JDK 21 (Eclipse Temurin) and Maven (latest stable 3.9.x) go under
  `/home/legends/asmashwan/.tools/`. They are not there yet: downloading and
  unpacking them is the first step of the build. That folder already exists
  and holds `platform-tools`, which must not be touched.
- Nothing is written outside Asma's encrypted folder. The Maven local
  repository lives under `.tools`, and for runs in the container Java's
  temporary folder points inside her folder too. Both are set from the
  environment, not in `pom.xml`, so the project stays portable.
- The same project must build and run on Asma's own computer. Its operating
  system is not known, so nothing may depend on one: no shell scripts are
  needed to build or run, and the README covers Windows and macOS/Linux.

## 7. Approaches

The sheet already fixes the big choices: a text protocol with one command per
line, one thread per client, sockets and JDBC. Sending Java objects or JSON
instead would contradict the protocol example, so those are out.

What is still open is the client, because the sheet only asks for a server.

**A. A thin Java client where you type the sheet's commands (picked).** The
client connects, sends each typed line as it is, and prints each line the
server sends. It has two threads: one reads the keyboard, one listens to the
server. The server's lines are already readable text. What the teacher sees
on screen matches the sheet, and `telnet` or `nc` work just as well. Cost:
you type `MSG room1 hello` in full every time.

**B. A friendly client with its own commands.** You type `/join room1` and
then plain text; the client translates to the protocol. Nicer to chat in.
Cost: more code to explain, and the screen no longer looks like the sheet.

**C. No client.** Only the server; test with `telnet` or `nc`. Least code.
Cost: nothing to show for client-side sockets, and Windows has no `telnet`
or `nc` installed by default.

Claude picked A and proposed it to Asma, who approved the design as written.
It is the smallest client that still shows client-side networking and a
second thread, and it keeps the screen identical to the sheet.

## 8. Design

Everything in this section that the sheet does not state is Claude's
proposal. Section 11 lists those calls in one place for Asma to check.

### 8.1 Project layout

One Maven project, `console-chat-server`. Base package `chat`, with
`chat.server` and `chat.client`.

The build produces two runnable jars, each with everything it needs inside:

    java -jar chat-server.jar [port] [database-file]
    java -jar chat-client.jar [host] [port]

Defaults: port `5050`, database file `chat.db` in the current folder, host
`localhost`. Port 5000 is avoided because a Mac keeps it busy (AirPlay).

### 8.2 What a session looks like

Two terminals. Lines without a prefix are typed by the user.

    Terminal 1 (user1)                      Terminal 2 (user2)

    OK Welcome. Commands: REGISTER LOGIN JOIN MSG HISTORY QUIT
    REGISTER user1 pass1
    OK Registered user1. Now log in.
    LOGIN user1 pass1
    OK Logged in as user1
    JOIN room1
    OK Joined room1
                                            (user2 logs in)
                                            JOIN room1
                                            OK Joined room1
    * user2 joined room1
    MSG room1 Hello all!
    [room1] 14:05 user1: Hello all!         [room1] 14:05 user1: Hello all!
    HISTORY room1 5
    --- room1: last 1 messages ---
    [room1] 2026-12-05 14:05 user1: Hello all!
    --- end ---
    QUIT
    OK Bye
                                            * user1 left room1

### 8.3 Protocol

Text over TCP, UTF-8, one message per line ending in `\n` (a `\r` before it
is ignored, so `telnet` works). A line longer than 1024 characters is refused.

Client to server. These six verbs are the whole protocol, exactly as in the
sheet. The verb is accepted in any letter case.

| Line | Allowed when | Meaning |
|---|---|---|
| `REGISTER <username> <password>` | not logged in | Create an account. Does not log in. |
| `LOGIN <username> <password>` | not logged in | Log in. |
| `JOIN <room>` | logged in | Enter a room. The room appears if it is new. |
| `MSG <room> <text>` | logged in, and in that room | Send text to the room. The text is the rest of the line. |
| `HISTORY <room> <count>` | logged in, and in that room | The last `count` messages of the room, oldest first. `count` may be left out; then it is 10. |
| `QUIT` | always | Close the connection. |

Server to client. Every line is ready to show to a person as it is:

| Line starts with | Meaning |
|---|---|
| `OK ` | The command worked. |
| `ERR ` | The command failed, with the reason. The connection stays open. |
| `[room] HH:mm user: text` | A live message in a room. |
| `* ` | A notice: someone joined or left a room, or the server is stopping. |
| `--- ` | Start and end of a history block. Lines between them are old messages with date and time: `[room] yyyy-MM-dd HH:mm user: text`. |

Times are shown in the time zone of the server's computer.

A wrong number of arguments gets a usage reply, for example
`ERR Usage: MSG <room> <text>`. An unknown verb gets
`ERR Unknown command`, followed by the list of commands.

### 8.4 Rules

- **Username:** 3 to 16 characters; English letters, digits and underscore.
  Exact match: `Asma` and `asma` are different accounts.
- **Password:** 4 to 64 characters, no spaces (it is one word in the
  protocol). The sheet's `pass1` must be accepted.
- **Room name:** 1 to 20 characters; English letters, digits, underscore and
  dash. Exact match.
- **Message text:** 1 to 500 characters after trimming spaces at both ends.
  Any language.
- **History count:** a whole number from 1 to 100. Anything else gives an
  `ERR`; the number is not quietly changed.
- **Register:** a taken name gives `ERR Username already taken`. Registering
  does not log you in; the sheet's example registers and then logs in.
- **Login:** a wrong name or wrong password both give
  `ERR Wrong username or password`. `LOGIN` or `REGISTER` while already
  logged in gives `ERR Already logged in as <name>`.
- **Before login,** only `REGISTER`, `LOGIN` and `QUIT` work. Anything else
  gives `ERR Log in first`.
- **The same account** may be logged in from two clients at once. Each
  connection has its own set of joined rooms.
- **Rooms:** a connection can be in several rooms at once; that is why `MSG`
  names the room. Joining a room you are already in gives
  `OK Already in <room>`. A room is not stored in its own table: it exists
  while someone is in it, and its past messages stay in `messages`.
- **Join and leave notices:** when a connection joins a room, the others in
  that room see `* user2 joined room1`. When it quits or disconnects, the
  others in each of its rooms see `* user2 left room1`. Notices are not saved.
- **MSG:** you must have joined the room, otherwise `ERR Join <room> first`.
  The server stamps the time, saves the message, then sends it to every
  connection in the room, the sender included. That returned line is the
  sender's confirmation; there is no separate `OK`.
- **HISTORY:** you must have joined the room. The reply is a block as in 8.2.
  A room with no messages gives an empty block. The block is sent as one
  unit, so a live message cannot land in the middle of it.
- **QUIT:** the server replies `OK Bye`, removes the connection from its
  rooms, and closes it.

### 8.5 Server

The main parts. Class names are suggestions.

- **ServerMain:** reads the port and database file, opens the database, starts
  the server.
- **ChatServer:** owns the `ServerSocket`. One thread accepts connections.
  Each accepted connection gets a `ClientHandler` running on its own thread.
- **ClientHandler:** one per connection. Reads lines, splits them into verb
  and arguments, checks whether the verb is allowed in the current state,
  calls the services, sends replies. Remembers who is logged in on this
  connection and which rooms it has joined.
- **Rooms:** which connections are in which room. Shared by all threads, so
  it must be thread-safe. Sends a line to everyone in a room.
- **AccountService:** register and check a login. Uses `PasswordHasher` and
  the database.
- **PasswordHasher:** PBKDF2 with HMAC-SHA256, which is built into Java, so
  no extra library. A new random 16-byte salt per user, 600,000 iterations.
  The salt, the iteration count and the hash are stored together as one text
  value in the `password` column. Comparison takes the same time whether it
  matches or not.
- **MessageStore:** saves a message; reads back the last N messages of a
  room with the sender's username.
- **Database:** opens SQLite and creates the two tables when they do not
  exist.

Threading rules:

- Several threads may send to the same client at once (its own handler, and
  other handlers sending to a room). Sending one line, or one history block,
  to a client is done under a lock for that client, so lines never mix.
- Database access must be safe when many handler threads use it together.
- Registering a name is "check that it is free, then insert" as one locked
  step, because the sheet's table has no unique rule to fall back on.
- A message is saved first and sent to the room after. If saving fails, it
  is not sent, so the screen and the history never disagree.
- Nobody in a room misses a message. When two people send at the same
  instant, two clients may show those two lines in a different order; the
  order in the history (by `id`) is the official one. No room-wide lock is
  added to prevent that.

What happens when things go wrong:

- **A client vanishes** (closed window, killed program): its handler notices,
  removes the connection from its rooms, tells the others, closes the socket.
  This cleanup always runs, whatever ended the handler.
- **Sending to one client fails:** that client is dropped. The others in the
  room still get the message.
- **A database error during a command:** the client gets
  `ERR Server error, try again`. The server logs the details. The connection
  stays open.
- **The port is in use:** the server prints a clear message and exits with
  code 1.
- **The server is stopped (Ctrl+C):** it tells the clients
  (`* Server is shutting down`), closes the connections and the database.

The server prints a log line with a timestamp for: start, stop, connection
opened and closed, register, login (success and failure), join, and errors.
It never logs a password, so it never logs a raw `REGISTER` or `LOGIN` line.

### 8.6 Database

One SQLite file. The tables are created with the sheet's statements, changed
only by adding `IF NOT EXISTS` so the server can start a second time:

    CREATE TABLE IF NOT EXISTS users(id INTEGER PRIMARY KEY AUTOINCREMENT, username TEXT, password TEXT);
    CREATE TABLE IF NOT EXISTS messages(id INTEGER PRIMARY KEY AUTOINCREMENT, user_id INTEGER, room TEXT, content TEXT, created_at INTEGER);

No other tables, columns or indexes.

- `users.password` holds the password hash, never the password itself.
- `messages.user_id` is the sender's `users.id`.
- `messages.created_at` is `System.currentTimeMillis()`: milliseconds since
  1970.
- History is read newest-first by `id` with a limit, then shown oldest first,
  joined to `users` for the name.

Every query uses a `PreparedStatement` with parameters. No SQL is built by
joining strings with user input.

### 8.7 Client

- **ClientMain:** reads host and port, connects.
- **Keyboard thread:** reads each line the user types and sends it unchanged.
- **Main thread:** prints each line the server sends, unchanged.

The client knows nothing about the commands. When the server closes the
connection (after `QUIT`, or when the server stops), the client prints
`Disconnected from server.` and exits. At end of input (Ctrl+D, Ctrl+Z, or
input piped from a file) the client stops sending, still prints what the
server answers, and exits when the server closes the connection. Ctrl+C
exits at once. When the server cannot be reached, the client prints a clear
message and exits with code 1.

### 8.8 Tests

Automated tests with JUnit, all run by one Maven command, with no manual
setup. They use a temporary database file and a free port chosen at run time.
For that, the server must be startable and stoppable from inside a test.

- Splitting a line into verb and arguments, including bad lines.
- Validation rules for usernames, passwords, room names, text and count.
- Password hasher: the right password matches, a wrong one does not, two
  hashes of the same password differ.
- Account service and message store against a real temporary SQLite file.
- **The sheet's example:** one socket sends the six lines exactly as the
  sheet has them, and every one succeeds.
- The schema: after start-up, the two tables have exactly the sheet's columns.
- End to end with several plain socket clients: two users in a room see each
  other's messages; a user in another room does not; history returns the
  right count in the right order; commands before login are refused; a wrong
  password is refused; a sudden disconnect produces a leave notice.
- Concurrency: many clients send many messages to one room at the same
  moment. Everyone receives all of them and the database holds exactly that
  many rows.
- After a server restart on the same database file, accounts still log in and
  history is still there.

Before the work is called done, the real server and two real clients are run
in the container and the session is checked by eye.

### 8.9 README

Written for Asma and for her teacher:

- What the project is, and the assignment text.
- What to install on her own computer (JDK 21, Maven).
- How to build, run the server, run a client. Windows and macOS/Linux.
- The six commands with an example session.
- A short map from each line of the sheet's requirements to the classes that
  implement it.
- Known limitations.

### 8.10 Delivery

The project is its own git repository, with local commits. Nothing is pushed
anywhere unless Asma asks. How she moves it to her own computer (her GitHub,
or a download) is her choice at the end.

## 9. Known limitations

These are accepted, and listed in the README:

- **Traffic is not encrypted.** A password travels as plain text between
  client and server, and it is visible on screen while typing, because the
  sheet's protocol puts it in the command line. Hashing protects the stored
  password only.
- **Typing and incoming messages share one screen.** A message that arrives
  while you are typing appears in the middle of your line.
- **Non-Latin text depends on the terminal.** The socket is always UTF-8, but
  a Windows console may need `chcp 65001` to show Kurdish or Arabic properly.
- **A very slow client can delay a room message** for a moment, because
  sending waits for each client in turn.
- **A silent network drop is not noticed quickly.** The server only finds out
  when a later send to that client fails. Until then the connection still
  counts as in its rooms. Asma runs everything on one computer, where this
  cannot happen, so no heartbeat is built.

## 9a. Changes made after the final review (2026-12-05)

Decided by Claude during the build and the review that followed. Asma had asked for the work to
go ahead without further questions.

- **Server lines end in `\r\n`,** not only `\n` as section 8.3 reads. Telnet on Windows and PuTTY
  in raw mode show a bare `\n` as a staircase. Our client, `nc` and the tests accept both.
- **Joining a room and choosing who is told about it is one locked step.** Otherwise a user who
  joined a moment later could be told about the earlier join.
- **A slow client:** the limitation in section 9 is stronger than "for a moment". A client that
  stops reading entirely can hold up its room until it reads again or disconnects. Fixing that
  needs an output queue and a writer thread for every client, which section 5 rules out. Stopping
  the server no longer waits for such a client.
- **Newer Java versions:** the server jar and the tests allow the SQLite driver's native library
  explicitly, so Java 24 and later print no warnings. Checked on Java 21 and 25.
- **At the instant of joining a busy room,** a message can reach the joiner just before the
  `OK Joined` line. Accepted: the user is put in the room first so that an OK always means "you
  are in".

## 10. Left to the builder

- Class and method names beyond the ones suggested.
- Plain threads or an `ExecutorService` for "one thread per client".
- How Maven produces the two runnable jars.
- How database access is made thread-safe (one guarded connection is enough
  at this size).
- The exact text format of the stored password hash. Tests may use fewer
  iterations to stay fast.
- The exact wording of `OK` and `ERR` texts not given above.
- Library versions: the latest stable release of each, not a milestone or
  release candidate.
- How the SQLite driver's logging warning is silenced.

## 11. Claude's calls, for Asma to check

The sheet does not decide these. Each is the simplest choice that does not
contradict it. Asma approved them on 2026-12-05 without changes.

1. A thin Java client is included (approach A).
2. Passwords are hashed, and the hash is stored in the sheet's `password`
   column.
3. You must `JOIN` a room before `MSG` or `HISTORY` on it.
4. One connection can be in several rooms.
5. The same account can be logged in twice.
6. Join and leave notices are shown.
7. The sender sees their own message come back as the confirmation.
8. `HISTORY room1` without a number means 10; the most is 100.
9. Limits: username 3 to 16, password 4 to 64, room name 1 to 20, text up to
   500.
10. Usernames and room names are exact match (case matters).
11. `created_at` is in milliseconds.
12. Usernames are kept unique by the server code, because the sheet's table
    has no unique rule and the table is not changed.
13. Java 21 and Maven, as Asma chose before the sheet arrived. Port 5050 and
    the file name `chat.db` are Claude's defaults.
