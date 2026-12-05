# Console Chat Server with Accounts

A chat system for the terminal, written in Java. One server program, many client programs.
People register an account, log in, join chat rooms, send messages and read a room's history.
Accounts and messages are kept in a SQLite database.

## The assignment

> **Project 2: Console Chat Server with Accounts**
>
> **Objective:** Implement a multi-client chat system with user registration, login, and chat room
> functionality using sockets and JDBC.
>
> **Description:** Users register and log in to chat rooms. Messages and accounts are stored in a
> database. Server handles each client on a separate thread.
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

## What you need

- JDK 21 or newer (tested with 21 and 25). Check with `java -version`.
- Maven 3.9 or newer. Check with `mvn -v`.

The commands below are the same on Windows, macOS and Linux.

## Build

```
mvn clean package
```

This runs the tests and creates two programs in the `target` folder:

- `target/chat-server.jar`: the server
- `target/chat-client.jar`: the client

## Run

Start the server in one terminal:

```
java -jar target/chat-server.jar
```

It listens on port 5050 and keeps its data in `chat.db` in the current folder. Both can be
changed: `java -jar target/chat-server.jar 6000 mychat.db`. Use another port when 5050 is
already taken. Stop the server with Ctrl+C.

Start a client in another terminal. Open as many as you like:

```
java -jar target/chat-client.jar
```

It connects to `localhost` on port 5050. To reach a server elsewhere, give the host and port:
`java -jar target/chat-client.jar 192.168.1.20 6000`.

The server speaks plain text, so `telnet localhost 5050` or `nc localhost 5050` work as a client too.

On Windows, the first start may bring up a firewall question about Java. For chatting on one
computer either answer works; to let other computers connect, allow it.

## Commands

Type these in the client. Capitals are not required.

| Command | What it does | Example |
|---|---|---|
| `REGISTER <username> <password>` | Creates an account. It does not log you in. | `REGISTER user1 pass1` |
| `LOGIN <username> <password>` | Logs you in. | `LOGIN user1 pass1` |
| `JOIN <room>` | Enters a room. The room is created if it is new. | `JOIN room1` |
| `MSG <room> <text>` | Sends a message to everyone in the room. | `MSG room1 Hello all!` |
| `HISTORY <room> <count>` | Shows the last messages of the room. Without a count it shows 10. | `HISTORY room1 5` |
| `QUIT` | Leaves and closes the connection. | `QUIT` |

What the server sends back:

- A line starting with `OK` when a command worked, or `ERR` and the reason when it did not.
- `MSG` has no `OK` line: your own message comes back as a chat line, like everyone else sees it.
  A chat line starts with the room name in brackets.
- `HISTORY` answers with a block: `--- room1: last 2 messages ---`, the old messages with their
  date, then `--- end ---`.
- A line starting with `*` is a notice: someone joined or left, or the server is stopping.

A session with two users, each in their own terminal:

```
Terminal 1 (user1)                               Terminal 2 (user2)

OK Welcome. Commands: REGISTER LOGIN JOIN MSG HISTORY QUIT
REGISTER user1 pass1
OK Registered user1. Now log in.
LOGIN user1 pass1
OK Logged in as user1
JOIN room1
OK Joined room1
                                                 (user2 registers and logs in)
                                                 JOIN room1
                                                 OK Joined room1
* user2 joined room1
MSG room1 Hello all!
[room1] 14:34 user1: Hello all!                  [room1] 14:34 user1: Hello all!
                                                 MSG room1 Hi user1
[room1] 14:34 user2: Hi user1                    [room1] 14:34 user2: Hi user1
HISTORY room1 5
--- room1: last 2 messages ---
[room1] 2026-12-05 14:34 user1: Hello all!
[room1] 2026-12-05 14:34 user2: Hi user1
--- end ---
QUIT
OK Bye
Disconnected from server.
                                                 * user1 left room1
```

Rules:

- Username: 3 to 16 English letters, digits or underscore.
- Password: 4 to 64 characters, no spaces.
- Room name: 1 to 20 English letters, digits, underscore or dash.
- Message: up to 500 characters, in any language.
- You must log in before `JOIN`, and join a room before `MSG` or `HISTORY` on it.

## How the requirements are met

| Requirement | Where in the code |
|---|---|
| TCP-based multi-client chat server | `ChatServer`: a `ServerSocket` and a loop that accepts connections |
| Each client on a separate thread | `ChatServer.acceptClients` starts one `Thread` per `ClientHandler` |
| Register and login | `ClientHandler.register` and `login`, which use `AccountService` and `PasswordHasher` |
| Join rooms | `ClientHandler.join`, which uses `Rooms` |
| Send messages | `ClientHandler.message`: saves with `MessageStore`, then sends with `Rooms` |
| Get history | `ClientHandler.history`, which uses `MessageStore.lastMessages` |
| Store chat logs in the database | `MessageStore` and `Database` |
| The database schema | `Database`: the two `CREATE TABLE` statements from the assignment |
| The protocol | `Command` splits a line, `Validation` checks it, `Replies` holds every answer |
| Sockets and JDBC | `java.net.ServerSocket` and `Socket`; `java.sql` with the SQLite driver |
| The client | `chat.client.ChatClient` and `ClientMain` |

The code is in two packages: `chat.server` and `chat.client`.

## How it works

Follow one message, `MSG room1 Hello all!`, typed by user1:

1. In the client, the **keyboard thread** reads the line and writes it to the socket.
2. In the server, **user1's own thread** (`ClientHandler.run`) reads the line.
   `Command.parse` splits it into the verb `MSG` and the rest.
3. `ClientHandler.message` checks it: logged in, valid room name, user1 is in `room1`, valid text.
4. The server notes the time and `MessageStore.save` inserts a row into the `messages` table.
5. `Rooms.send` gives the finished line to every client in `room1`, user1 included.
6. In each client, the **main thread** reads the line from the socket and prints it.

Threads in the server: one thread accepts new connections, and every connected client has its
own thread. Because these threads share data, three things are protected by a lock
(`synchronized`):

- **The database connection.** All threads share one connection, so only one may use it at a time.
  The same lock makes "is this username free?" and "insert it" a single step, so two people
  cannot register the same name at the same moment.
- **The room list** in `Rooms`, because clients join and leave while messages are being sent.
- **Each client's output.** Several threads can send to the same client at once. The lock keeps
  their lines from mixing, and keeps a history block in one piece.

Passwords are never stored. `PasswordHasher` turns a password into a hash with PBKDF2
(HMAC-SHA256, a random salt for every user, 600,000 rounds), and that hash is what goes into the
`password` column. Registering and logging in take a moment for this reason: the hashing is
slow on purpose, to make guessing passwords slow.

## Tests

```
mvn test
```

There are more than 100 automated tests. They cover:

- splitting a line into a command, and the rules for names, passwords, rooms and messages;
- password hashing;
- accounts and messages against a real SQLite file;
- a real server on a free port with real socket connections: the six lines of the assignment's
  protocol example, several users in several rooms, history, bad input, a client that disappears,
  ten clients sending at the same moment, and a server restart;
- the real client.

## Known limitations

- **The traffic is not encrypted.** A password travels as plain text between client and server,
  and it is visible on screen while you type it, because the protocol puts it in the command.
  Hashing protects the stored password only. Use it on one computer or a network you trust.
- **Typing and incoming messages share one screen.** A message that arrives while you are typing
  appears in the middle of your line.
- **Text that is not Latin depends on the terminal.** The network side is always UTF-8, but the
  terminal must be UTF-8 too, both to show and to type Kurdish or Arabic. A Windows console may
  need `chcp 65001` first.
- **A client that stops reading can hold up its room.** The server sends to the clients in a room
  one after another and waits for each. If one client stops taking data (its window is paused or
  frozen) and a lot of text builds up for it, messages in that room wait until it reads again or
  disconnects. Other rooms keep working, and the server can still be stopped.
- **A network that drops silently is not noticed at once.** The server finds out when it next
  tries to send to that client.
- **At the instant you join a busy room**, a message sent at that same moment can show up just
  before your `OK Joined` line.

## Choices where the assignment is silent

1. A small Java client is included. The assignment only asks for a server.
2. Passwords are hashed, and the hash is stored in the `password` column of the given schema.
3. You must `JOIN` a room before `MSG` or `HISTORY` on it.
4. One connection can be in several rooms, which is why `MSG` names the room.
5. The same account can be logged in from two clients at once.
6. Others in a room see a notice when someone joins or leaves.
7. The sender sees their own message come back; that is the confirmation.
8. `HISTORY room1` without a number means 10, and the most is 100.
9. The length limits listed under Commands.
10. Usernames and room names are case-sensitive: `Asma` and `asma` are different.
11. `created_at` is the time in milliseconds since 1970.
12. Usernames are kept unique by the server code, because the given `users` table has no unique rule.
13. Default port 5050 and database file `chat.db`.
