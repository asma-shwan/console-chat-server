package chat.server;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Who is in which chat room right now.
 *
 * A room is not stored anywhere: it exists as long as somebody is in it.
 * All client threads share this one object, so the methods that read or change the map are
 * synchronized: only one thread at a time may touch it.
 */
public final class Rooms {

    private final Map<String, Set<Recipient>> membersByRoom = new HashMap<>();

    /** Puts someone in a room. Returns false when they were already in it. */
    public synchronized boolean join(String room, Recipient who) {
        return membersByRoom.computeIfAbsent(room, name -> new HashSet<>()).add(who);
    }

    public synchronized boolean isMember(String room, Recipient who) {
        Set<Recipient> members = membersByRoom.get(room);
        return members != null && members.contains(who);
    }

    /** Takes someone out of every room and returns the names of the rooms they were in, sorted. */
    public synchronized List<String> leaveAll(Recipient who) {
        List<String> roomsLeft = new ArrayList<>();
        Iterator<Map.Entry<String, Set<Recipient>>> rooms = membersByRoom.entrySet().iterator();
        while (rooms.hasNext()) {
            Map.Entry<String, Set<Recipient>> room = rooms.next();
            if (room.getValue().remove(who)) {
                roomsLeft.add(room.getKey());
            }
            if (room.getValue().isEmpty()) {
                rooms.remove(); // nobody left: forget the room
            }
        }
        Collections.sort(roomsLeft);
        return roomsLeft;
    }

    /** Sends a line to everyone in the room. */
    public void send(String room, String line) {
        for (Recipient member : membersOf(room)) {
            member.send(line);
        }
    }

    /** Sends a line to everyone in the room except one (used for "user2 joined" notices). */
    public void sendToOthers(String room, String line, Recipient except) {
        for (Recipient member : membersOf(room)) {
            if (member != except) {
                member.send(line);
            }
        }
    }

    // Returns a copy made while holding the lock. The actual sending then happens without the
    // lock, so one slow client cannot block other people from joining or leaving.
    private synchronized List<Recipient> membersOf(String room) {
        Set<Recipient> members = membersByRoom.get(room);
        return members == null ? List.of() : new ArrayList<>(members);
    }
}
