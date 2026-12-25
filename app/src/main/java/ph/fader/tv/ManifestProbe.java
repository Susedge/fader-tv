package ph.fader.tv;

import java.io.IOException;
import java.io.InputStream;
import java.io.StringReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

import javax.xml.parsers.ParserConfigurationException;
import javax.xml.parsers.SAXParserFactory;

import org.xml.sax.Attributes;
import org.xml.sax.InputSource;
import org.xml.sax.SAXException;
import org.xml.sax.helpers.DefaultHandler;

import ph.fader.tv.StreamHealth.Result;

/** A hint, not a playback gate. Inspect only the top-level HLS or DASH manifest prefix. */
final class ManifestProbe {
    static final int MAX_BYTES = 4096;
    static final String USER_AGENT = "FaderTV/1.4 (Android TV)";

    static Result check(String source) {
        HttpURLConnection connection = null;
        try {
            URL url = new URL(source);
            if (!Channel.allowedManifest(source)) {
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
                return inspect(source, in);
            }
        } catch (IOException ignored) {
            return Result.UNKNOWN;
        } finally {
            if (connection != null) connection.disconnect();
        }
    }

    static Result inspect(String source, InputStream in) throws IOException {
        return Channel.isDash(source) ? inspectDash(in) : inspect(in);
    }

    private static String prefix(InputStream in) throws IOException {
        byte[] bytes = new byte[MAX_BYTES];
        int total = 0;
        while (total < bytes.length) {
            if (Thread.currentThread().isInterrupted()) return null;
            int n = in.read(bytes, total, bytes.length - total);
            if (n <= 0) break;
            total += n;
        }
        String text = new String(bytes, 0, total, StandardCharsets.UTF_8);
        return text.startsWith("\uFEFF") ? text.substring(1) : text;
    }

    static Result inspect(InputStream in) throws IOException {
        String text = prefix(in);
        if (text == null) return Result.UNKNOWN;
        String prefix = text.trim();
        if (!prefix.startsWith("#EXTM3U")) return Result.REJECTED;
        if (prefix.contains("#EXT-X-ENDLIST")) return Result.REJECTED;
        if (prefix.contains("#EXT-X-STREAM-INF:") || prefix.contains("#EXTINF:")
                || prefix.contains("#EXT-X-TARGETDURATION:")) return Result.MANIFEST;
        return Result.UNKNOWN;
    }

    static Result inspectDash(InputStream in) throws IOException {
        String text = prefix(in);
        if (text == null) return Result.UNKNOWN;
        // Parse only in-memory text. Do not process DTDs or resolve any referenced URLs.
        if (!text.trim().startsWith("<") || text.contains("<!DOCTYPE") || text.contains("<!ENTITY")) {
            return Result.REJECTED;
        }
        DashPrefix dash = new DashPrefix();
        SAXParserFactory factory = SAXParserFactory.newInstance();
        factory.setNamespaceAware(true);
        try {
            factory.newSAXParser().parse(new InputSource(new StringReader(text)), dash);
        } catch (ParserConfigurationException unavailable) {
            return Result.UNKNOWN;
        } catch (SAXException incomplete) {
            // Range responses usually end inside an element. Only positive evidence
            // before the cut counts; a partial header alone is still inconclusive.
            if (!dash.rejected && text.trim().endsWith("</MPD>")) return Result.REJECTED;
        }
        if (dash.rejected) return Result.REJECTED;
        return dash.period ? Result.MANIFEST : Result.UNKNOWN;
    }

    private static final class DashPrefix extends DefaultHandler {
        boolean root, period, rejected;

        @Override public InputSource resolveEntity(String publicId, String systemId) throws SAXException {
            throw new SAXException("External references disabled");
        }

        @Override public void startElement(String uri, String tag, String qName, Attributes attrs) {
            if (!root) {
                root = true;
                rejected = !"MPD".equals(tag) || "static".equals(attrs.getValue("type"))
                        || (!uri.isEmpty() && !"urn:mpeg:dash:schema:mpd:2011".equals(uri));
            } else if ("Period".equals(tag)) {
                period = true;
            } else if ("ContentProtection".equals(tag)) {
                rejected = true;
            }
        }
    }
}
