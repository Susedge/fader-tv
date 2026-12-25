package ph.fader.tv;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import ph.fader.tv.HlsHealth.Result;

public class HlsHealthTest {
    private final HlsHealth health = new HlsHealth();
    private final List<String> pair = Arrays.asList("primary", "mirror");

    @Test public void prefersActualPlaybackToGoodManifestAndPreservesOriginalOrder() {
        health.record("mirror", Result.PLAYED, 0);
        health.record("primary", Result.MANIFEST, 0);
        assertEquals(Arrays.asList("mirror", "primary"), health.ordered(pair, 1));
        assertEquals("primary", pair.get(0));
        assertEquals(pair, health.ordered(pair, 120_000));
    }

    @Test public void badManifestDemotesWithoutBlockingAndAdvisoryExpires() {
        health.record("primary", Result.REJECTED, 100);
        assertEquals(Arrays.asList("mirror", "primary"), health.ordered(pair, 101));
        assertFalse(health.unavailable(Collections.singletonList("primary"), 101));
        assertNull(health.cached("primary", 20_100));
        assertEquals(pair, health.ordered(pair, 20_100));
    }

    @Test public void onlyRecentPlaybackFailuresForEveryMirrorFlagTheChannel() {
        assertFalse(health.unavailable(Collections.emptyList(), 0));
        health.record("primary", Result.FAILED, 100);
        assertFalse(health.unavailable(pair, 101));
        health.record("mirror", Result.FAILED, 500);
        assertTrue(health.unavailable(pair, 44_999));
        assertFalse(health.unavailable(pair, 45_100));
        health.record("primary", Result.FAILED, 45_105);
        health.record("mirror", Result.PLAYED, 45_110);
        assertFalse(health.unavailable(pair, 45_111));
        assertEquals("mirror", health.ordered(pair, 45_111).get(0));
    }

    @Test public void transientChecksDoNotReorderAnUntestedBackup() {
        health.record("primary", Result.UNKNOWN, 0);
        assertEquals(pair, health.ordered(pair, 5000));
        assertNull(health.cached("primary", 10_000));
    }

    @Test public void recognizesMasterAndMediaWithoutFollowingTheirUrls() throws IOException {
        assertEquals(Result.MANIFEST, inspect("\uFEFF#EXTM3U\r\n#EXT-X-STREAM-INF:BANDWIDTH=64\r\nlow.m3u8"));
        assertEquals(Result.MANIFEST, inspect("#EXTM3U\n#EXT-X-KEY:METHOD=AES-128,URI=\"key\"\n#EXTINF:5,\nchunk.ts"));
        assertEquals(Result.REJECTED, inspect("<html>Sign in</html>"));
        assertEquals(Result.REJECTED, inspect("#EXTM3U\n#EXTINF:5,\nchunk.ts\n#EXT-X-ENDLIST"));
        assertEquals(Result.UNKNOWN, inspect("#EXTM3U\n#EXT-X-VERSION:3"));
    }

    @Test public void readsAtMostThePrefixAndDeclinesNonManifestTargets() throws IOException {
        ByteArrayInputStream in = new ByteArrayInputStream(new byte[HlsProbe.MAX_BYTES + 128]);
        assertEquals(Result.REJECTED, HlsProbe.inspect(in));
        assertEquals(128, in.available());
        assertEquals(Result.UNKNOWN, HlsProbe.check("https://example.invalid/segment.ts"));
        assertEquals(Result.UNKNOWN, HlsProbe.check("https://example.invalid/key"));
        assertEquals(Result.UNKNOWN, HlsProbe.check("http://example.invalid/master.m3u8"));
    }

    private static Result inspect(String text) throws IOException {
        return HlsProbe.inspect(new ByteArrayInputStream(text.getBytes(StandardCharsets.UTF_8)));
    }
}
