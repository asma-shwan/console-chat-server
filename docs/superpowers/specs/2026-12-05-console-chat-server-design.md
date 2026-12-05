# Console Chat Server with Accounts: Design

Date: 2026-12-05
Owner: Asma Shwan
Status: waiting for approval

## 1. Intent

A chat application for a university practice project. One Java server and
many Java clients, all running in the terminal. People register an account,
log in, and chat.

The point of the project is to demonstrate five things at an intermediate
level, without unnecessary complexity: object-oriented design, networking,
multithreading, database management, and account authentication. Asma has to
be able to read every part of it and explain it to an examiner.

She will develop and test it on her own computer, running one server and
several clients.

## 2. Goals

Accounts:

- Register a new account.
- Log in and log out.
- Usernames are unique.
- Passwords are stored hashed, never as plain text.
- Accounts are saved in SQLite and survive a server restart.
- One account cannot be logged in twice at the same time.

Chat:

- One public chat room.
- Private messages between two users.
- A list of who is online.
- A timestamp on every message.
- Message history is saved.
- Many users can chat at the same time.

## 3. Non-goals

These are left out on purpose:

- Admin roles, kicking, banning (Asma said no admin controls).
- More than one room.
- A graphical or web client. Telnet as a client.
- Encrypting the traffic (TLS). See Known limitations.
- Keeping a private message for someone who is offline and delivering it later.
- Changing or resetting a password, deleting an account.
- File transfer, editing or deleting messages, text formatting.
- Automatic reconnect.
- Limiting login attempts.
- Packaging as a service or a Docker image.

## 4. Anti-goals

The project fails, even if it works, when any of these is true:

- It uses frameworks or heavy libraries (Spring, Netty, an ORM, a JSON
  library, a terminal UI library). The only runtime dependency is the SQLite
  JDBC driver, plus whatever small thing is needed to silence that driver's
  logging warning.
- The code is too clever to explain. Prefer plain classes, clear names and
  short methods. Where a threading decision is made, a short comment says why.
- A plain-text password is stored or printed anywhere: database, server log,
  error message.

## 5. Constraints

Decided by Asma:

- Java 21, Maven, SQLite, plain Java TCP sockets (`java.net`), multithreading,
  password hashing, console interface, client and server as separate programs.
- A custom Java client, not Telnet.

From the environment:

- The work is done inside the container `asmashwan-dev` on the shared server,
  in `/home/legends/asmashwan/console-chat-server`. These files can only be
  reached from inside that container (`docker exec asmashwan-dev ...`).
- The container is Debian 12, x64, user `node`, no root and no `sudo`. It has
  internet access. It has no Java and no Maven.
- JDK 21 (Eclipse Temurin) and Maven (latest stable 3.9.x) are unpacked under
  `/home/legends/asmashwan/.tools/`. That folder already exists and holds
  `platform-tools`, which must not be touched. The Maven local repository also
  lives under `.tools`, so nothing is written outside Asma's encrypted folder.
- The same project must build and run on Asma's own computer. Its operating
  system is not known, so nothing may depend on one: no shell scripts are
  needed to build or run, and the README covers Windows and macOS/Linux.

## 6. Approaches

Three ways were considered. All use Java 21, Maven, SQLite, TCP sockets and
salted password hashing.

**A. Text lines and one thread per client (picked).** Client and server send
one line of text per message. The server gives each connected client its own
thread from a thread pool. One Maven project with three packages: `server`,
`client`, `common`. Easy to read, debug and explain, and the multithreading
is plainly visible. Cost: a small message parser written by hand.

**B. Java objects over the socket.** Both sides send serialized objects with
`ObjectOutputStream`. More classes to show for OOP and no parsing. Cost:
Java's built-in serialization is considered unsafe and is discouraged, and it
is hard to see what went wrong on the wire.

**C. JSON messages, virtual threads, separate Maven modules.** Closer to
industry practice. Cost: an extra library, more Maven setup, and virtual
threads hide the thread handling the project is meant to show.

Asma picked A. It shows all five topics with the least extra complexity.

## 7. Design

Parts marked *(proposal)* were filled in by Claude and shown to Asma. She has
not objected, but she has not explicitly confirmed each one either.

### 7.1 Project layout

One Maven project, `console-chat-server`. Base package `chat`, with:

- `chat.common`: what both sides share. The protocol (verbs, parsing a line,
  building a line) and the validation rules.
- `chat.server`: the server.
- `chat.client`: the client.

The build produces two runnable jars, each with everything it needs inside:

    java -jar chat-server.jar [port] [database-file]
    java -jar chat-client.jar [host] [port]

Defaults *(proposal)*: port `5000`, database file `chat.db` in the current
folder, host `localhost`.

### 7.2 What the user sees *(proposal)*

    Connected to chat server at localhost:5000
    Type /register <username> or /login <username>. /help lists all commands.

    /login asma
    Password: (hidden)
    Welcome, asma. 3 users online.
    --- last 20 messages ---
    [14:02] bilal: hi everyone
    [14:03] sara: hello
    ---
    good afternoon
    [14:05] asma: good afternoon
    [14:05] * omar joined
    /pm bilal are you free?
    [14:06] (private to bilal) are you free?
    [14:06] (private from bilal) yes
    /users
    Online (4): asma, bilal, omar, sara
    /logout
    Logged out.

Client commands:

| Typed | Does |
|---|---|
| `/register <username>` | Asks for a password twice (hidden), creates the account. Does not log in. |
| `/login <username>` | Asks for the password (hidden), logs in. |
| any line not starting with `/` | Sends it to the public room. |
| `/pm <username> <text>` | Private message. |
| `/users` | Who is online. |
| `/history` | Last 50 public messages. |
| `/history <username>` | Last 50 private messages between you and that user. |
| `/logout` | Logs out. The connection stays open, so you can log in again. |
| `/quit` | Closes the client. End of input (Ctrl+D, Ctrl+Z) and Ctrl+C do the same. |
| `/help` | Lists the commands. |

A line that starts with `/` but is not a known command is not sent. The
client prints `Unknown command. Type /help.`

Display rules:

- Public message: `[HH:mm] sender: text`
- Private message you sent: `[HH:mm] (private to bob) text`
- Private message you received: `[HH:mm] (private from alice) text`
- Notice: `[HH:mm] * text`
- A message from an earlier day shows the date too: `[yyyy-MM-dd HH:mm]`.
- Times are shown in the local time zone of the client's computer.
- A success reply is printed as it is. A failure is printed as `Error: text`.

Hidden password input uses `System.console()`. When there is no console
(input is redirected, or some IDE run windows), the client reads the password
as a normal visible line and says so in one line first.

### 7.3 Rules

*(proposal)*

- **Username:** 3 to 16 characters; English letters (A to Z, a to z), digits
  and underscore only. Unique ignoring case (`Asma` and `asma` are the same
  account). Shown the way it was registered. Login accepts any case. Only
  usernames are limited this way: message text can be in any language.
- **Password:** 6 to 64 characters, any characters, spaces allowed.
- **Message text:** 1 to 500 characters after trimming spaces at both ends.
- **Registering** does not log you in.
- **Login failure** says `Wrong username or password` for both causes.
- **Second login:** if the account is already online, the new login is
  refused with `This account is already logged in`. The first session stays.
- **Join and leave:** when someone logs in, logs out or disconnects, everyone
  else who is logged in gets a notice (`* sara joined`, `* sara left`). Notices
  are not saved.
- **Private messages:** only to a user who is online. Otherwise
  `bilal is offline`. An unknown name gives `No such user`. You cannot message
  yourself. Private messages are saved, and both sides can read them later
  with `/history <username>`, also when the other person is offline.
- **History on login:** the last 20 public messages, oldest first.
- **Server time:** the server stamps each message when it receives it. That
  one timestamp is saved and sent to everyone.
- **Sending:** the sender gets their own public message back from the server
  like everyone else, so the screen shows the same line and time for all.

### 7.4 Protocol

Text over TCP. UTF-8 on the socket, always. One message per line, ending in
`\n` (a `\r` before it is ignored). A line is a verb in capitals, then
arguments separated by one space. The last argument may contain spaces: it is
the rest of the line. A line longer than 1024 characters is refused.

Client to server:

| Line | Allowed when | Meaning |
|---|---|---|
| `REGISTER <username> <password>` | logged out | Create an account. |
| `LOGIN <username> <password>` | logged out | Log in. |
| `MSG <text>` | logged in | Public message. |
| `PM <username> <text>` | logged in | Private message. |
| `USERS` | logged in | Ask who is online. |
| `HISTORY` | logged in | Last 50 public messages. |
| `HISTORY <username>` | logged in | Last 50 private messages with that user. |
| `LOGOUT` | logged in | Log out, keep the connection. |
| `QUIT` | always | Close the connection. |

A verb used in the wrong state, an unknown verb or a badly formed line gets
an `ERR` reply. The connection stays open.

Server to client:

| Line | Meaning |
|---|---|
| `OK <text>` | The last command worked. The text is for display. |
| `ERR <text>` | The last command failed. The text is for display. |
| `MSG <millis> <sender> <text>` | A public message. |
| `PM <millis> <sender> <recipient> <text>` | A private message. Goes to both the sender and the recipient. |
| `INFO <millis> <text>` | A notice: join, leave, server shutting down. |
| `USERS <name> <name> ...` | Online users, in alphabetical order. |
| `HISTORY_BEGIN <title>` | Start of a block of old messages. |
| `HISTORY_END` | End of that block. |

`<millis>` is the server's time in milliseconds since 1970 (UTC). Between
`HISTORY_BEGIN` and `HISTORY_END` the server sends ordinary `MSG` or `PM`
lines, oldest first. The server sends a history block as one unit, so a live
message cannot land in the middle of it.

The server decides everything. The client only turns typed commands into
protocol lines and turns protocol lines into text on the screen.

### 7.5 Server

The main parts. Class names are suggestions.

- **ServerMain:** reads the port and database file, opens the database, starts
  the server.
- **ChatServer:** owns the `ServerSocket`. One thread accepts connections.
  Each accepted connection becomes a `ClientHandler` that runs on a thread
  from a thread pool (`ExecutorService`). At most 100 clients at once
  *(proposal)*; one more gets `ERR Server is full` and is closed.
- **ClientHandler:** one per connection. Reads lines, parses them, checks
  whether the verb is allowed in the current state (logged out, or logged in
  as someone), calls the services, sends replies.
- **OnlineUsers:** who is logged in right now, and the handler for each. It
  is shared by all threads, so it must be thread-safe. Claiming a username at
  login is a single atomic step. That is what makes "no double login" hold
  when two clients try at the same instant.
- **AccountService:** register and check a login. Uses `PasswordHasher` and
  the database.
- **PasswordHasher:** PBKDF2 with HMAC-SHA256, which is built into Java, so
  no extra library *(proposal)*. A new random 16-byte salt per user, 600,000
  iterations. The salt and the iteration count are stored with the hash.
  Comparison takes the same time whether it matches or not.
- **MessageStore:** saves messages, reads back the last N public messages and
  the last N private messages between two users.
- **Database:** opens SQLite and creates the tables when they do not exist.

Threading rules:

- Several threads may send to the same client at once (its own handler, and
  other handlers that are broadcasting). Sending one line, or one history
  block, to a client is done under a lock for that client, so lines never mix.
- Database access must be safe when many handler threads use it together.
- A message is saved first and broadcast after. If saving fails, it is not
  broadcast, so the screen and the history never disagree.

What happens when things go wrong:

- **A client vanishes** (closed window, killed program): its handler notices,
  removes the user from `OnlineUsers`, tells the others, closes the socket.
  This cleanup always runs, whatever ended the handler. There is no heartbeat
  (no ping lines in the protocol); see Known limitations.
- **Sending to one client fails:** that client is dropped. The broadcast
  continues to everyone else.
- **A database error during a command:** the client gets
  `ERR Server error, try again`. The server logs the details. The connection
  stays open.
- **The port is in use:** the server prints a clear message and exits with
  code 1.
- **The server is stopped (Ctrl+C):** it tells the clients
  (`INFO ... Server is shutting down`), closes the connections, the thread
  pool and the database.

The server prints a log line with a timestamp for: start, stop, connection
opened and closed, register, login (success and failure), logout, and errors.
It never logs a password. It does not log the text of private messages.

### 7.6 Database

One SQLite file with two tables.

`users`

| Column | Type | Notes |
|---|---|---|
| `id` | integer, primary key | |
| `username` | text, not null | unique ignoring case |
| `password_hash` | text, not null | hash with its salt and iteration count |
| `created_at` | integer, not null | milliseconds since 1970 |

`messages`

| Column | Type | Notes |
|---|---|---|
| `id` | integer, primary key | |
| `sender_id` | integer, not null | refers to `users.id` |
| `recipient_id` | integer, may be null | null means the public room |
| `body` | text, not null | |
| `sent_at` | integer, not null | milliseconds since 1970 |

Every query uses a `PreparedStatement` with parameters. No SQL is built by
joining strings with user input. The unique rule on `username` in the
database is the final guard against two people registering the same name at
the same instant.

### 7.7 Client

- **ClientMain:** reads host and port, connects, starts the two loops.
- **Input loop** (main thread): reads what the user types, handles the
  `/commands`, sends protocol lines.
- **Listener** (second thread): reads lines from the server and prints them
  in the formats above.

When the server cannot be reached, the client prints a clear message and
exits with code 1. When the connection drops later, it prints
`Disconnected from server.` and exits.

### 7.8 Tests

Automated tests with JUnit, all run by one Maven command, with no manual
setup. They use a temporary database file and a free port chosen at run time.
For that, the server must be startable and stoppable from inside a test.

- Protocol: parsing and building every kind of line, including bad lines.
- Validation rules for usernames, passwords and message text.
- Password hasher: the right password matches, a wrong one does not, two
  hashes of the same password differ.
- Account service and message store against a real temporary SQLite file.
- End to end: start the server, connect several plain socket clients, and
  walk through register, login, refused second login, public message, private
  message, online list, history, logout and a sudden disconnect.
- Concurrency: many clients send many messages at the same moment. Everyone
  receives all of them and the database holds exactly that many rows.

Before the work is called done, the real server and two real clients are run
in the container and the session is checked by eye.

### 7.9 README

Written for Asma and for an examiner:

- What the project is.
- What to install on her own computer (JDK 21, Maven).
- How to build, run the server, run a client. Windows and macOS/Linux.
- The list of client commands.
- A short map: which classes show OOP, networking, multithreading, database
  work and authentication.
- Known limitations.

### 7.10 Delivery

The project is its own git repository, with local commits. Nothing is pushed
anywhere unless Asma asks. How she moves it to her own computer (her GitHub,
or a download) is her choice at the end.

## 8. Known limitations

These are accepted, and listed in the README:

- **Traffic is not encrypted.** A password travels as plain text between
  client and server. That is fine on one computer or a trusted network, and it
  is not safe over the internet. Hashing protects the stored password only.
- **Typing and incoming messages share one screen.** In a plain console, a
  message that arrives while you are typing appears in the middle of your
  line. Fixing that needs a terminal library, which is out of scope.
- **Non-Latin text depends on the terminal.** The socket is always UTF-8, but
  a Windows console may need `chcp 65001` to show Kurdish or Arabic properly.
- **A very slow client can delay a broadcast** for a moment, because sending
  waits for each client in turn.
- **A silent network drop is not noticed quickly.** When a client's network
  dies without closing the connection (Wi-Fi lost, laptop asleep), the server
  only finds out when a later send to that client fails. Until then the user
  still shows as online and cannot log in again. Asma runs the server and the
  clients on one computer, where this cannot happen, so no heartbeat is built.
- **At the instant of login**, a message sent in the same millisecond may
  show twice (once in the history block, once live) or be missed from the
  block. Rare, and accepted.

## 9. Left to the builder

- Class and method names beyond the ones suggested.
- The kind of thread pool and how the 100-client limit is enforced.
- How Maven produces the two runnable jars.
- How database access is made thread-safe (one guarded connection is enough
  at this size).
- The exact stored format of the password hash, as long as salt and iteration
  count are stored with it. Tests may use fewer iterations to stay fast.
- The exact wording of `OK` and `ERR` texts not given above.
- Whether the client prints a prompt such as `> `.
- Library versions: the latest stable release of each, not a milestone or
  release candidate.
- How the SQLite driver's logging warning is silenced.
