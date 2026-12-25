package ph.fader.tv;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONException;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.List;

/** The optional owner-hosted catalog never replaces the built-in fallback unless usable. */
final class Sources {
    private static final int MAX_BYTES = 128 * 1024;

    static List<Channel> load(Context context, SharedPreferences prefs) {
        String cached = prefs.getString("catalog", "");
        if (!cached.isEmpty() && !BuildConfig.CATALOG_URL.isEmpty()
                && BuildConfig.CATALOG_URL.equals(prefs.getString("origin", ""))) {
            try {
                return usable(cached);
            } catch (JSONException | IllegalArgumentException ignored) {
                prefs.edit().remove("catalog").apply();
            }
        }
        try (InputStream in = context.getAssets().open("channels.json")) {
            return usable(read(in));
        } catch (IOException | JSONException e) {
            throw new IllegalStateException("Invalid bundled channel catalog", e);
        }
    }

    static List<Channel> usable(String json) throws JSONException {
        List<Channel> channels = Channel.parse(json);
        boolean hasLive = false;
        for (Channel channel : channels) {
            if (!channel.embeddedOnly()) hasLive = true;
            else if (channel.embedTarget().isEmpty()) {
                throw new IllegalArgumentException("Missing in-app player ID");
            }
        }
        if (!hasLive) throw new IllegalArgumentException("No live TV channels");
        return channels;
    }

    static void update(SharedPreferences prefs) {
        String url = BuildConfig.CATALOG_URL;
        if (url.isEmpty()) return;
        try {
            HttpURLConnection connection = (HttpURLConnection) new URL(url).openConnection();
            connection.setConnectTimeout(3500);
            connection.setReadTimeout(4000);
            connection.setUseCaches(false);
            try (InputStream in = connection.getInputStream()) {
                String json = read(in);
                usable(json);
                prefs.edit().putString("catalog", json).putString("origin", url).apply();
            } finally {
                connection.disconnect();
            }
        } catch (IOException | JSONException | IllegalArgumentException ignored) {
            // Keep the last known good catalog.
        }
    }

    private static String read(InputStream in) throws IOException {
        ByteArrayOutputStream result = new ByteArrayOutputStream();
        byte[] buffer = new byte[4096];
        int count;
        while ((count = in.read(buffer)) != -1) {
            if (Thread.currentThread().isInterrupted() || result.size() + count > MAX_BYTES) {
                throw new IOException("Catalog download stopped");
            }
            result.write(buffer, 0, count);
        }
        return new String(result.toByteArray(), StandardCharsets.UTF_8);
    }
}
