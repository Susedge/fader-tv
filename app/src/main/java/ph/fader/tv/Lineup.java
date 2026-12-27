package ph.fader.tv;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** D-pad navigation. Filtering never changes the underlying channel order. */
final class Lineup {
    static final String[] GROUPS = {
            "All", "Philippines", "News", "Movies", "Sports", "Entertainment",
            "Cartoons", "Documentaries", "Favorites"
    };
    static final int FAVORITES = GROUPS.length - 1;
    static final int PAGE_SIZE = 6;

    static boolean isChannelGroup(String name) {
        // All and Favorites are built from the catalog and the viewer's preferences.
        for (int i = 1; i < FAVORITES; i++) if (GROUPS[i].equals(name)) return true;
        return false;
    }
    final List<Channel> all;
    final List<Channel> visible = new ArrayList<>();
    final Set<String> favorites;
    int group, index;

    Lineup(List<Channel> all, Set<String> favorites, String last) {
        this.all = all;
        this.favorites = new HashSet<>(favorites);
        visible.addAll(all);
        select(find(last));
    }

    Channel current() { return visible.isEmpty() ? null : visible.get(index); }

    Channel find(String id) {
        for (Channel c : all) if (c.id.equals(id)) return c;
        return null;
    }

    void select(Channel c) {
        if (c == null) return;
        if (!visible.contains(c)) {
            group = 0;
            rebuild();
        }
        index = visible.indexOf(c);
    }

    boolean number(int n) {
        for (Channel c : all) {
            if (c.number == n) {
                select(c);
                return true;
            }
        }
        return false;
    }

    /** Only an exact Fader Remote preset can change the selection. Never accept a stream URL. */
    boolean selectRemoteChannel(String link) {
        String prefix = "fadertv://open?channel=";
        if (link == null || !link.startsWith(prefix)) return false;
        String digits = link.substring(prefix.length());
        return digits.matches("[0-9]{1,2}") && number(Integer.parseInt(digits));
    }

    void move(int step) {
        if (!visible.isEmpty()) index = (index + step + visible.size()) % visible.size();
    }

    void page(int direction) {
        if (visible.isEmpty()) return;
        index = Math.max(0, Math.min(visible.size() - 1, index + direction * PAGE_SIZE));
    }

    void changeGroup(int delta) {
        setGroup((group + delta + GROUPS.length) % GROUPS.length);
    }

    void setGroup(int target) {
        Channel previous = current();
        group = target;
        rebuild();
        index = Math.max(0, visible.indexOf(previous));
    }

    boolean toggleFavorite() {
        Channel c = current();
        if (c == null) return false;
        boolean added = favorites.add(c.id);
        if (!added) favorites.remove(c.id);
        if (group == FAVORITES) rebuild();
        return added;
    }

    private void rebuild() {
        visible.clear();
        for (Channel c : all) {
            if (group == 0 || GROUPS[group].equals(c.group)
                    || (group == FAVORITES && favorites.contains(c.id))) visible.add(c);
        }
        index = Math.max(0, Math.min(index, visible.size() - 1));
    }
}
