package ph.fader.tv;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONException;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Small metadata requests only. YouTube plays in its own app, never in our HLS player. */
final class Sources {
    private static final int MAX_BYTES = 128 * 1024;
    private static final Pattern CANONICAL = Pattern.compile(
            "<link\\s+rel=[\"']canonical[\"']\\s+href=[\"'](https://www\\.youtube\\.com/watch\\?v=[A-Za-z0-9_-]{11})[\"']");

    static List<Channel> load(Context context, SharedPreferences prefs) {
        String cached = prefs.getString("catalog", "");
        if (!cached.isEmpty() && !BuildConfig.CATALOG_URL.isEmpty()
                && BuildConfig.CATALOG_URL.equals(prefs.getString("origin", ""))) {
            try {
                return Channel.parse(cached);
            } catch (JSONException | IllegalArgumentException ignored) {
                prefs.edit().remove("catalog").apply();
            }
        }
        try (InputStream in = context.getAssets().open("channels.json")) {
            return Channel.parse(read(in));
        } catch (IOException | JSONException e) {
            throw new IllegalStateException("Invalid bundled channel catalog", e);
        }
    }

    // An optional owner-hosted lineup is cached only after validation and applied at next launch.
    static void update(SharedPreferences prefs) {
        String url = BuildConfig.CATALOG_URL;
        if (url.isEmpty()) return;
        try {
            String json = get(url, false);
            Channel.parse(json);
            prefs.edit().putString("catalog", json).putString("origin", url).apply();
        } catch (IOException | JSONException | IllegalArgumentException ignored) {
            // A broken or unreachable update never replaces a working catalog.
        }
    }

    static String watchLink(String page) {
        if (!page.endsWith("/live")) return page;
        // Some TV versions accept watch links but not a broadcaster's /@handle/live URL.
        try {
            return resolve(page, get(page, true));
        } catch (IOException ignored) {
            return page;
        }
    }

    static String resolve(String page, String html) {
        Matcher match = CANONICAL.matcher(html);
        return match.find() ? match.group(1) : page;
    }

    private static String get(String url, boolean headOnly) throws IOException {
        HttpURLConnection connection = (HttpURLConnection) new URL(url).openConnection();
        connection.setConnectTimeout(3500);
        connection.setReadTimeout(4000);
        connection.setUseCaches(false);
        if (headOnly) connection.setRequestProperty("User-Agent", "Mozilla/5.0 (Android TV)");
        try (InputStream in = connection.getInputStream()) {
            return headOnly ? livePageHeader(in) : read(in);
        } finally {
            connection.disconnect();
        }
    }

    // The canonical link can occur late in a page. Retain just the current block and
    // an overlap long enough to match tags that straddle two reads.
    static String livePageHeader(InputStream in) throws IOException {
        InputStreamReader reader = new InputStreamReader(in, StandardCharsets.UTF_8);
        char[] block = new char[8192];
        String tail = "";
        for (int total = 0; total < 1536 * 1024 && !Thread.currentThread().isInterrupted();) {
            int n = reader.read(block);
            if (n < 0) break;
            total += n;
            String part = tail + new String(block, 0, n);
            if (CANONICAL.matcher(part).find()) return part;
            tail = part.substring(Math.max(0, part.length() - 200));
        }
        return "";
    }

    private static String read(InputStream in) throws IOException {
        ByteArrayOutputStream result = new ByteArrayOutputStream();
        byte[] buffer = new byte[4096];
        int count;
        while ((count = in.read(buffer)) != -1) {
            if (Thread.currentThread().isInterrupted()) throw new IOException("Cancelled");
            if (result.size() + count > MAX_BYTES) {
                throw new IOException("Catalog too large");
            }
            result.write(buffer, 0, count);
        }
        return new String(result.toByteArray(), StandardCharsets.UTF_8);
    }
}
