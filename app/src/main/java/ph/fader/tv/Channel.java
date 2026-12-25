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
import java.util.regex.Pattern;

/** A stable ID, not the display number, carries preferences across lineup changes. */
final class Channel {
    private static final Pattern SESSION_FIELDS = Pattern.compile(
            "(?:^|[&;])(?:authinfo|userid|usersessionid|sessionid|stbid|deviceid|access_token|authorization|password|token|signature|policy|key-pair-id)=",
            Pattern.CASE_INSENSITIVE);
    final String id, name, group, description, monogram;
    final int number;
    final List<String> streams;

    private Channel(JSONObject item, boolean allowLegacy) throws JSONException {
        id = item.getString("id");
        name = item.getString("name").trim();
        String category = item.getString("group");
        // Owner-hosted 1.0 catalogs can still be used after the guide expansion.
        group = "Explore".equals(category) ? "Documentaries" : category;
        number = item.getInt("number");
        description = item.getString("description").trim();
        if (item.length() != 6) throw new IllegalArgumentException("Unexpected catalog fields");
        if (!id.matches("[a-z0-9-]{1,40}") || name.isEmpty() || name.length() > 45
                || number < 1 || number > 99 || description.isEmpty() || description.length() > 120
                || name.contains("\n") || description.contains("\n")
                || !Lineup.isChannelGroup(group)) {
            throw new IllegalArgumentException("Invalid channel: " + id);
        }

        JSONArray urls = item.getJSONArray("streams");
        if (urls.length() < 1 || urls.length() > 5) throw new IllegalArgumentException("Invalid source count");
        List<String> sources = new ArrayList<>();
        for (int i = 0; i < urls.length(); i++) {
            String value = urls.getString(i);
            if (!allowedManifest(value) || sources.contains(value)) {
                throw new IllegalArgumentException("Invalid or duplicate TV source: " + id);
            }
            if (allowLegacy || value.startsWith("https://")) sources.add(value);
        }
        streams = Collections.unmodifiableList(sources);
        monogram = initials(name);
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

    // Select the decoder from the path, never from a query value or the first mirror.
    static boolean isDash(String value) {
        String path = URI.create(value).getPath();
        return path != null && path.toLowerCase(Locale.ROOT).endsWith(".mpd");
    }

    // Keep the original host exceptions for legacy HLS only. A reusable catalog
    // shouldn't contain anyone's account, device or expiring session information.
    static boolean allowedManifest(String value) {
        if (value.length() > 2048) return false;
        final URI uri;
        try {
            uri = URI.create(value);
        } catch (IllegalArgumentException invalid) {
            return false;
        }
        if (uri.getHost() == null || uri.getUserInfo() != null || uri.getFragment() != null) return false;
        if (uri.getQuery() != null && SESSION_FIELDS.matcher(uri.getQuery()).find()) return false;
        String path = uri.getPath().toLowerCase(Locale.ROOT);
        if (!path.endsWith(".m3u8") && !path.endsWith(".mpd")) return false;
        String host = uri.getHost().toLowerCase(Locale.ROOT);
        if (host.matches("(^|.*\\.)(youtube\\.com|youtu\\.be|youtube-nocookie\\.com|googlevideo\\.com)\\.?")) {
            return false;
        }
        if ("https".equals(uri.getScheme())) return true;
        if (!"http".equals(uri.getScheme()) || uri.getQuery() != null || !path.endsWith(".m3u8")) return false;
        switch (uri.getRawAuthority()) {
            case "23.237.104.106:8080":
            case "23.237.104.27:8080":
            case "edge02.cdn.omxx.net":
            case "122.55.252.134:8443":
                return true;
            default: return false;
        }
    }

    static List<Channel> parse(String json) throws JSONException {
        return parse(json, true);
    }

    static List<Channel> parse(String json, boolean allowLegacy) throws JSONException {
        JSONArray array = new JSONArray(json);
        if (array.length() == 0 || array.length() > 99) throw new IllegalArgumentException("Bad lineup");
        Set<String> ids = new HashSet<>();
        Set<Integer> numbers = new HashSet<>();
        List<Channel> result = new ArrayList<>();
        for (int i = 0; i < array.length(); i++) {
            Channel c = new Channel(array.getJSONObject(i), allowLegacy);
            if (!ids.add(c.id) || !numbers.add(c.number)) {
                throw new IllegalArgumentException("Duplicate ID or number");
            }
            if (!c.streams.isEmpty()) result.add(c);
        }
        if (result.isEmpty()) throw new IllegalArgumentException("No compatible TV stations");
        return Collections.unmodifiableList(result);
    }

    String digits() { return number < 10 ? "0" + number : String.valueOf(number); }
}
