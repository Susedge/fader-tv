package ph.fader.tv;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;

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
        // Discard any pre-1.3 catalog that contained web page links.
        if (prefs.contains("catalog")) prefs.edit().remove("catalog").apply();
        String cached = prefs.getString("tvCatalog", "");
        if (!cached.isEmpty() && !BuildConfig.CATALOG_URL.isEmpty()
                && BuildConfig.CATALOG_URL.equals(prefs.getString("origin", ""))) {
            try {
                return Channel.parse(cached, Build.VERSION.SDK_INT >= 24);
            } catch (JSONException | IllegalArgumentException ignored) {
                prefs.edit().remove("tvCatalog").apply();
            }
        }
        try (InputStream in = context.getAssets().open("channels.json")) {
            return Channel.parse(read(in), Build.VERSION.SDK_INT >= 24);
        } catch (IOException | JSONException e) {
            throw new IllegalStateException("Invalid bundled channel catalog", e);
        }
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
                Channel.parse(json, Build.VERSION.SDK_INT >= 24);
                prefs.edit().putString("tvCatalog", json).putString("origin", url).apply();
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
