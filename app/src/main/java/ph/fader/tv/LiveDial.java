package ph.fader.tv;

import java.util.HashSet;
import java.util.Set;

/** The channel on the TV and the guide cursor are intentionally separate. */
final class LiveDial {
    interface Health { boolean unavailable(Channel c); }

    final Lineup guide;
    private final Health health;
    private int tunedGroup;
    private Channel tuned, lastPlaying;
    private final Set<String> attempted = new HashSet<>();

    LiveDial(Lineup guide, String lastId, Health health) {
        this.guide = guide;
        this.health = health;
        Channel last = guide.find(lastId);
        if (nativeChannel(last)) lastPlaying = last;
        Channel first = lastPlaying;
        if (first == null) {
            for (Channel c : guide.all) {
                if (nativeChannel(c) && guide.favorites.contains(c.id)) {
                    first = c;
                    break;
                }
            }
        }
        if (first == null) first = alternative();
        // Health hints are short-lived; a cold start must still work during an outage.
        if (first == null) {
            for (Channel c : guide.all) if (nativeChannel(c)) { first = c; break; }
        }
        tune(first);
    }

    private static boolean nativeChannel(Channel c) {
        return c != null && !c.embeddedOnly();
    }

    Channel station() { return tuned; }

    void tune(Channel station) {
        if (!nativeChannel(station)) throw new IllegalArgumentException("Not a live TV station");
        guide.select(station);
        tunedGroup = guide.group;
        tuned = station;
        attempted.clear();
    }

    void restore() {
        guide.setGroup(tunedGroup);
        guide.select(tuned);
        // Removing the last favorite may invalidate the previously tuned group.
        tunedGroup = guide.group;
    }

    /** Leave the cursor at the next broadcast, keeping the last direct station as a safe return. */
    Channel nextBroadcast(int step, boolean fromEmbedded) {
        if (!fromEmbedded) restore();
        int oldIndex = guide.index;
        for (int i = 1; i < guide.visible.size(); i++) {
            guide.move(step);
            Channel c = guide.current();
            if (c.broadcast() && !health.unavailable(c)) return c;
        }
        guide.index = oldIndex;
        return null;
    }

    void playing() {
        lastPlaying = tuned;
        attempted.clear();
    }

    private boolean eligible(Channel c) {
        return nativeChannel(c) && !attempted.contains(c.id) && !health.unavailable(c);
    }

    private Channel alternative() {
        if (eligible(lastPlaying)) return lastPlaying;
        for (String id : new String[]{"cltv36", "filamtv", "al-jazeera"}) {
            Channel candidate = guide.find(id);
            if (eligible(candidate)) return candidate;
        }
        for (Channel c : guide.all) if (eligible(c)) return c;
        return null;
    }

    /** Recover after the player exhausted all of the station's own mirrors. Never loop forever. */
    boolean recover(boolean browsing) {
        attempted.add(tuned.id);
        if (attempted.size() >= 3) return false;
        Channel next = alternative();
        if (next == null) return false;
        tuned = next;
        tunedGroup = 0;
        if (!browsing) restore();
        return true;
    }

    void resetFailures() { attempted.clear(); }
}
