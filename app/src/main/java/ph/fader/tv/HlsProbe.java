package ph.fader.tv;

import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

import ph.fader.tv.HlsHealth.Result;

/** A hint, not a playback gate. Only inspect a small prefix of the catalog's top-level HLS URL. */
final class HlsProbe {
    static final int MAX_BYTES = 4096;
    static final String USER_AGENT = "FaderTV/1.2 (Android TV)";

    static Result check(String source) {
        HttpURLConnection connection = null;
        try {
            URL url = new URL(source);
            if (!"https".equals(url.getProtocol()) || !url.getPath().endsWith(".m3u8")) {
                return Result.UNKNOWN;
            }
            connection = (HttpURLConnection) url.openConnection();
            connection.setConnectTimeout(1000);
            connection.setReadTimeout(1000);
            connection.setUseCaches(false);
            connection.setInstanceFollowRedirects(false);
            connection.setRequestProperty("User-Agent", USER_AGENT);
            connection.setRequestProperty("Accept-Encoding", "identity");
            connection.setRequestProperty("Range", "bytes=0-" + (MAX_BYTES - 1));
            int code = connection.getResponseCode();
            if (code == 404 || code == 410 || code == 451) return Result.REJECTED;
            // Redirects, throttling and CDNs that disallow ranges are left to the real player.
            if (code != 200 && code != 206) return Result.UNKNOWN;
            try (InputStream in = connection.getInputStream()) {
                return inspect(in);
            }
        } catch (IOException ignored) {
            return Result.UNKNOWN;
        } finally {
            if (connection != null) connection.disconnect();
        }
    }

    static Result inspect(InputStream in) throws IOException {
        byte[] bytes = new byte[MAX_BYTES];
        int total = 0;
        while (total < bytes.length) {
            if (Thread.currentThread().isInterrupted()) return Result.UNKNOWN;
            int n = in.read(bytes, total, bytes.length - total);
            if (n < 0) break;
            total += n;
        }
        String prefix = new String(bytes, 0, total, StandardCharsets.UTF_8)
                .replace("\uFEFF", "").trim();
        if (!prefix.startsWith("#EXTM3U")) return Result.REJECTED;
        if (prefix.contains("#EXT-X-ENDLIST")) return Result.REJECTED;
        if (prefix.contains("#EXT-X-STREAM-INF:") || prefix.contains("#EXTINF:")
                || prefix.contains("#EXT-X-TARGETDURATION:")) return Result.MANIFEST;
        return Result.UNKNOWN;
    }
}
