package ph.fader.tv;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Main-thread, process-local evidence. Playing a real frame outranks a promising manifest. */
final class StreamHealth {
    enum Result {
        PLAYED(3, 120_000), MANIFEST(2, 60_000), UNKNOWN(1, 10_000),
        REJECTED(0, 20_000), FAILED(-1, 45_000);

        final int priority;
        final int lifetimeMs;

        Result(int priority, int lifetimeMs) {
            this.priority = priority;
            this.lifetimeMs = lifetimeMs;
        }
    }

    private static final class Entry {
        final Result result;
        final long expires;

        Entry(Result result, long now) {
            this.result = result;
            expires = now + result.lifetimeMs;
        }
    }

    private final Map<String, Entry> entries = new LinkedHashMap<String, Entry>() {
        @Override protected boolean removeEldestEntry(Map.Entry<String, StreamHealth.Entry> eldest) {
            return size() > 128;
        }
    };

    void record(String url, Result result, long now) {
        entries.remove(url);
        entries.put(url, new Entry(result, now));
    }

    Result cached(String url, long now) {
        Entry entry = entries.get(url);
        return entry != null && now < entry.expires ? entry.result : null;
    }

    boolean unavailable(List<String> urls, long now) {
        for (String url : urls) {
            if (cached(url, now) != Result.FAILED) return false;
        }
        return !urls.isEmpty();
    }

    List<String> ordered(List<String> urls, long now) {
        List<String> copy = new ArrayList<>(urls);
        // Stable sort: ties preserve the owner's order; even failures stay eligible for retry.
        Collections.sort(copy, (a, b) -> priority(b, now) - priority(a, now));
        return copy;
    }

    private int priority(String url, long now) {
        Result result = cached(url, now);
        return result == null ? Result.UNKNOWN.priority : result.priority;
    }
}
