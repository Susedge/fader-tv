package ph.fader.tv;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.net.URI;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** A stable ID, not the display number, carries preferences across lineup changes. */
final class Channel {
    final String id, name, group, description, youtube;
    final int number;
    final List<String> streams;

    private Channel(JSONObject item) throws JSONException {
        id = item.getString("id");
        name = item.getString("name").trim();
        group = item.getString("group");
        number = item.getInt("number");
        description = item.getString("description").trim();
        youtube = item.optString("youtube", "");
        if (!id.matches("[a-z0-9-]{1,40}") || name.isEmpty() || name.length() > 45
                || number < 1 || number > 99 || description.isEmpty() || description.length() > 120
                || name.contains("\n") || description.contains("\n")
                || !("Philippines".equals(group) || "News".equals(group) || "Explore".equals(group))) {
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
        if (!youtube.isEmpty()) {
            URI target = https(youtube);
            if (!"www.youtube.com".equals(target.getHost()) || target.getPort() != -1
                    || !youtube.matches("https://www\\.youtube\\.com/(@[A-Za-z0-9._-]+/(live|streams)|watch\\?v=[A-Za-z0-9_-]{11})")) {
                throw new IllegalArgumentException("Bad YouTube link");
            }
        } else if (streams.isEmpty()) {
            throw new IllegalArgumentException("Missing stream");
        }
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

    boolean external() { return streams.isEmpty(); }
    String digits() { return number < 10 ? "0" + number : String.valueOf(number); }
}
