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
        lastPlaying = guide.find(lastId);
        Channel first = lastPlaying;
        if (first == null) {
            for (Channel c : guide.all) {
                if (guide.favorites.contains(c.id) && !health.unavailable(c)) {
                    first = c;
                    break;
                }
            }
        }
        if (first == null) first = alternative();
        // Health hints are short-lived; a cold start must still work during an outage.
        tune(first != null ? first : guide.all.get(0));
    }

    Channel station() { return tuned; }

    void tune(Channel station) {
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

    /** Skip a recently failed station while surfing, but allow explicit retries in the guide. */
    Channel nextBroadcast(int step) {
        restore();
        int oldIndex = guide.index;
        for (int i = 1; i < guide.visible.size(); i++) {
            guide.move(step);
            Channel c = guide.current();
            if (!health.unavailable(c)) return c;
        }
        guide.index = oldIndex;
        return null;
    }

    void playing() {
        lastPlaying = tuned;
        attempted.clear();
    }

    private boolean eligible(Channel c) {
        return c != null && !attempted.contains(c.id) && !health.unavailable(c);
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
