package ph.fader.tv;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** D-pad navigation. Filtering never changes the underlying channel order. */
final class Lineup {
    static final String[] GROUPS = {"All", "Philippines", "News", "Explore", "Favorites"};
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

    void move(int step) {
        if (!visible.isEmpty()) index = (index + step + visible.size()) % visible.size();
    }

    void changeGroup(int delta) {
        Channel previous = current();
        group = (group + delta + GROUPS.length) % GROUPS.length;
        rebuild();
        index = Math.max(0, visible.indexOf(previous));
    }

    boolean toggleFavorite() {
        Channel c = current();
        if (c == null) return false;
        boolean added = favorites.add(c.id);
        if (!added) favorites.remove(c.id);
        if (group == GROUPS.length - 1) rebuild();
        return added;
    }

    private void rebuild() {
        visible.clear();
        for (Channel c : all) {
            if (group == 0 || GROUPS[group].equals(c.group)
                    || (group == GROUPS.length - 1 && favorites.contains(c.id))) visible.add(c);
        }
        index = Math.max(0, Math.min(index, visible.size() - 1));
    }
}
