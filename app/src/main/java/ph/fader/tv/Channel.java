package ph.fader.tv;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.net.URI;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** A stable ID, not the display number, carries preferences across lineup changes. */
final class Channel {
    final String id, name, group, description, youtube, youtubeChannel, monogram;
    final int number;
    final List<String> streams;

    private Channel(JSONObject item) throws JSONException {
        id = item.getString("id");
        name = item.getString("name").trim();
        String category = item.getString("group");
        // Owner-hosted 1.0 catalogs can still be used after the guide expansion.
        group = "Explore".equals(category) ? "Documentaries" : category;
        number = item.getInt("number");
        description = item.getString("description").trim();
        youtube = item.optString("youtube", "");
        youtubeChannel = item.optString("youtubeChannel", "");
        if (!youtubeChannel.isEmpty() && !youtubeChannel.matches("UC[A-Za-z0-9_-]{22}")) {
            throw new IllegalArgumentException("Invalid channel identifier");
        }
        if (!id.matches("[a-z0-9-]{1,40}") || name.isEmpty() || name.length() > 45
                || number < 1 || number > 99 || description.isEmpty() || description.length() > 120
                || name.contains("\n") || description.contains("\n")
                || !Lineup.isChannelGroup(group)) {
            throw new IllegalArgumentException("Invalid channel: " + id);
        }

        JSONArray urls = item.getJSONArray("streams");
        if (urls.length() > 5) throw new IllegalArgumentException("Too many sources");
        List<String> sources = new ArrayList<>();
        for (int i = 0; i < urls.length(); i++) {
            String value = urls.getString(i);
            URI source = https(value);
            if (!source.getPath().endsWith(".m3u8")) throw new IllegalArgumentException("Not HLS");
            sources.add(value);
        }
        streams = Collections.unmodifiableList(sources);
        monogram = initials(name);
        if (!youtube.isEmpty()) {
            URI target = https(youtube);
            if (!"www.youtube.com".equals(target.getHost()) || target.getPort() != -1
                    || !youtube.matches("https://www\\.youtube\\.com/(@[A-Za-z0-9._-]+/(live|streams|videos)|watch\\?v=[A-Za-z0-9_-]{11})")) {
                throw new IllegalArgumentException("Bad YouTube link");
            }
        } else if (streams.isEmpty()) {
            throw new IllegalArgumentException("Missing stream");
        }
    }

    private static String initials(String title) {
        StringBuilder shortName = new StringBuilder();
        for (String word : title.split("[^A-Za-z0-9]+")) {
            if (word.isEmpty()) continue;
            if (shortName.length() == 0 && word.length() <= 3
                    && word.equals(word.toUpperCase(Locale.ROOT))) return word;
            shortName.append(word.charAt(0));
            if (shortName.length() == 2) break;
        }
        if (shortName.length() == 0) return title.substring(0, title.offsetByCodePoints(0, 1));
        return shortName.toString().toUpperCase(Locale.ROOT);
    }

    private static URI https(String value) {
        URI uri = URI.create(value);
        if (!"https".equals(uri.getScheme()) || uri.getHost() == null || uri.getUserInfo() != null
                || uri.getFragment() != null || value.length() > 2048) {
            throw new IllegalArgumentException("Invalid source");
        }
        return uri;
    }

    static List<Channel> parse(String json) throws JSONException {
        JSONArray array = new JSONArray(json);
        if (array.length() == 0 || array.length() > 99) throw new IllegalArgumentException("Bad lineup");
        Set<String> ids = new HashSet<>();
        Set<Integer> numbers = new HashSet<>();
        List<Channel> result = new ArrayList<>();
        for (int i = 0; i < array.length(); i++) {
            Channel c = new Channel(array.getJSONObject(i));
            if (!ids.add(c.id) || !numbers.add(c.number)) {
                throw new IllegalArgumentException("Duplicate ID or number");
            }
            result.add(c);
        }
        return Collections.unmodifiableList(result);
    }

    boolean embeddedOnly() { return streams.isEmpty(); }
    boolean broadcast() {
        return !embeddedOnly() || youtube.endsWith("/live") || youtube.contains("/watch?v=");
    }

    // These are player identifiers, never arbitrary page URLs or media extraction endpoints.
    String embedTarget() {
        if (youtube.isEmpty()) return "";
        if (youtube.contains("/watch?v=")) return youtube.substring(youtube.indexOf('=') + 1);
        if (youtubeChannel.isEmpty()) return "";
        if (youtube.endsWith("/live")) return "live_stream?channel=" + youtubeChannel;
        return "videoseries?list=UU" + youtubeChannel.substring(2);
    }

    String digits() { return number < 10 ? "0" + number : String.valueOf(number); }
}
