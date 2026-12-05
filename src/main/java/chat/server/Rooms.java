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

    /**
     * Puts someone in a room and sends {@code noticeForOthers} to the people who were already there.
     * Returns false, and tells nobody, when they were already in the room.
     *
     * Adding the newcomer and noting who was there before happen as one locked step. That is what
     * guarantees that a notice about a join only goes to people who were in the room at that
     * moment, and never to someone who came in a moment later.
     */
    public boolean join(String room, Recipient who, String noticeForOthers) {
        List<Recipient> alreadyThere;
        synchronized (this) {
            Set<Recipient> members = membersByRoom.computeIfAbsent(room, name -> new HashSet<>());
            alreadyThere = new ArrayList<>(members);
            boolean isNew = members.add(who);
            if (!isNew) {
                return false;
            }
        }
        // Sent after the lock is released, so one slow client cannot block the others.
        for (Recipient member : alreadyThere) {
            member.send(noticeForOthers);
        }
        return true;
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

    // Returns a copy made while holding the lock. The actual sending then happens without the
    // lock, so one slow client cannot block other people from joining or leaving.
    private synchronized List<Recipient> membersOf(String room) {
        Set<Recipient> members = membersByRoom.get(room);
        return members == null ? List.of() : new ArrayList<>(members);
    }
}
