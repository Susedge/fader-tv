package ph.fader.tv;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import org.junit.Before;
import org.junit.Test;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.Assert.*;

public class LineupTest {
    private List<Channel> channels;
    private Lineup lineup;

    @Before public void setUp() throws Exception {
        String json = new String(Files.readAllBytes(Paths.get("src/main/assets/channels.json")), StandardCharsets.UTF_8);
        channels = Channel.parse(json);
        lineup = new Lineup(channels, Collections.emptySet(), "");
    }

    @Test public void bundledChannelsHaveNativeStreamsAndStableDialNumbers() {
        assertTrue(lineup.number(7));
        assertEquals("gma", lineup.current().id);
        assertEquals("GMA 7", lineup.current().name);
        assertTrue(lineup.number(41));
        assertEquals("nba", lineup.current().id);
        assertEquals("NBA TV", lineup.current().name);
        assertTrue(lineup.number(80));
        assertEquals("cartoon-network", lineup.current().id);
        for (Channel station : channels) {
            assertSame(station, lineup.find(station.id));
            assertTrue(lineup.number(station.number));
            assertSame(station, lineup.current());
            assertFalse(station.id, station.streams.isEmpty());
            for (String stream : station.streams) assertTrue(station.id, Channel.allowedManifest(stream));
        }
    }

    @Test public void pinoyAdditionsTuneByNumberInTheirGuideGroups() {
        lineup.setGroup(List.of(Lineup.GROUPS).indexOf("Philippines"));
        for (int number : new int[]{7, 23, 24, 26, 27, 28}) {
            assertTrue(lineup.number(number));
            assertEquals("Philippines", Lineup.GROUPS[lineup.group]);
            assertEquals(1, lineup.current().streams.size());
            assertTrue(lineup.current().streams.get(0).startsWith("https://"));
        }
        lineup.setGroup(List.of(Lineup.GROUPS).indexOf("Sports"));
        for (int number : new int[]{40, 48, 49}) {
            assertTrue(lineup.number(number));
            assertEquals("Sports", Lineup.GROUPS[lineup.group]);
            assertTrue(lineup.current().id.endsWith("-ph"));
        }
    }

    @Test public void everyCategoryIsReachableAndWrapsBackToAll() {
        Set<Channel> visited = new HashSet<>();
        for (int group = 1; group < Lineup.FAVORITES; group++) {
            lineup.changeGroup(1);
            String category = Lineup.GROUPS[group];
            assertNotNull(category, lineup.current());
            for (Channel station : lineup.visible) {
                assertEquals(category, station.group);
                assertTrue(visited.add(station));
            }
        }
        assertEquals(new HashSet<>(channels), visited);
        lineup.changeGroup(1);
        assertNull(lineup.current());
        lineup.page(1);
        lineup.move(-1);
        assertEquals(0, lineup.index);
        assertFalse(lineup.toggleFavorite());
        lineup.changeGroup(1);
        assertEquals(0, lineup.group);
        assertEquals(channels, lineup.visible);
    }

    @Test public void arrowsWrapButPagesStopAtEdges() {
        lineup.move(-1);
        assertSame(channels.get(channels.size() - 1), lineup.current());
        lineup.move(1);
        assertSame(channels.get(0), lineup.current());
        lineup.page(-1);
        assertEquals(0, lineup.index);
        lineup.page(1);
        assertEquals(Lineup.PAGE_SIZE, lineup.index);
        lineup.select(channels.get(channels.size() - 2));
        lineup.page(1);
        assertEquals(channels.size() - 1, lineup.index);
        lineup.page(1);
        assertSame(channels.get(channels.size() - 1), lineup.current());
    }

    @Test public void restoreUsesIdEvenIfTheOwnerRenumbersOrRenamesAGroup() throws Exception {
        List<Channel> updated = catalog(item("other", 12, "News"), item("saved", 3, "Explore"));
        Lineup guide = new Lineup(updated, Set.of("other"), "saved");
        LiveDial dial = new LiveDial(guide, "saved", c -> false);
        assertEquals("saved", dial.station().id);
        assertEquals("03", dial.station().digits());
        assertEquals("Documentaries", dial.station().group);
        assertSame(dial.station(), guide.current());
    }

    @Test public void removedLastStationFallsBackToAnAvailableFavoriteThenAnyHealthyStation() {
        Set<String> oldFavorites = Set.of("retired", "cartoon-network");
        Lineup guide = new Lineup(channels, oldFavorites, "retired");
        LiveDial dial = new LiveDial(guide, "retired", c -> false);
        assertEquals("cartoon-network", dial.station().id);
        assertSame(dial.station(), guide.current());
        guide.changeGroup(-1);
        assertEquals(Collections.singletonList(dial.station()), guide.visible);
        guide.changeGroup(1);
        LiveDial fallback = new LiveDial(guide, "retired", c -> !c.id.equals("nba"));
        assertEquals("nba", fallback.station().id);
        assertSame(channels.get(0), new LiveDial(guide, "retired", c -> true).station());
    }

    @Test public void removingLastVisibleFavoriteRestoresTunedStationInAll() {
        Lineup guide = new Lineup(channels, Set.of("retired", "nba", "cartoon-network"), "nba");
        LiveDial dial = new LiveDial(guide, "nba", c -> false);
        guide.changeGroup(-1);
        assertEquals(Lineup.FAVORITES, guide.group);
        assertTrue(guide.number(80));
        assertFalse(guide.toggleFavorite());
        assertEquals("nba", guide.current().id);
        dial.tune(guide.current());
        assertNull(dial.nextBroadcast(1));
        assertFalse(guide.toggleFavorite());
        assertNull(guide.current());
        dial.restore();
        assertEquals(0, guide.group);
        assertSame(dial.station(), guide.current());
        assertTrue(guide.toggleFavorite());
        assertNotNull(dial.nextBroadcast(-1));
    }

    @Test public void remotePresetUsesCatalogAndCanLeaveTheActiveGroup() {
        LiveDial dial = new LiveDial(lineup, "nba", c -> false);
        lineup.setGroup(List.of(Lineup.GROUPS).indexOf("Sports"));
        assertTrue(lineup.selectRemoteChannel("fadertv://open?channel=7"));
        assertEquals("gma", lineup.current().id);
        assertEquals(0, lineup.group);
        dial.tune(lineup.current());
        assertTrue(lineup.selectRemoteChannel("fadertv://open?channel=07"));
        assertSame(dial.station(), lineup.current());
        assertTrue(lineup.selectRemoteChannel("fadertv://open?channel=41"));
        assertEquals("nba", lineup.current().id);
    }

    @Test public void invalidOrLaunchOnlyLinksDoNotReplaceCurrentStationOrGuideSelection() throws Exception {
        lineup = new Lineup(catalog(item("nba", 41, "Sports"), item("gma", 7, "Philippines"),
                item("tfc", 17, "Philippines")), Collections.emptySet(), "nba");
        LiveDial dial = new LiveDial(lineup, "nba", c -> false);
        lineup.changeGroup(1);
        lineup.number(17);
        Channel selected = lineup.current();
        for (String link : new String[]{null, "", "fadertv://open", "fadertv://open?channel=",
                "fadertv://open?channel=00", "fadertv://open?channel=05", "fadertv://open?channel=007",
                "fadertv://open?channel=-7", "fadertv://open?channel=+7", "fadertv://open?channel=７",
                "fadertv://open?channel=%37", "fadertv://open?channel=7#x", "fadertv://open?channel=7&channel=41",
                "fadertv://open?channel=7&url=https://example.org", "fadertv://open?channel=https://example.org",
                "fadertv://open/other?channel=7", "fadertube://open?channel=7", "other://open?channel=7"}) {
            assertFalse(link, lineup.selectRemoteChannel(link));
            assertEquals(link, 1, lineup.group);
            assertSame(link, selected, lineup.current());
            assertEquals(link, "nba", dial.station().id);
        }
    }

    @Test public void numericTuneEscapesFilterOnlyWhenNeeded() {
        lineup.number(41);
        lineup.setGroup(List.of(Lineup.GROUPS).indexOf("Sports"));
        assertTrue(lineup.number(41));
        assertEquals("Sports", Lineup.GROUPS[lineup.group]);
        assertFalse(lineup.number(0));
        assertEquals("nba", lineup.current().id);
        assertTrue(lineup.number(80));
        assertEquals(0, lineup.group);
        assertEquals("cartoon-network", lineup.current().id);
    }

    @Test public void browsingDoesNotRetuneAndBackRestoresPictureAndGroup() {
        LiveDial dial = new LiveDial(lineup, "nba", c -> false);
        lineup.setGroup(List.of(Lineup.GROUPS).indexOf("Sports"));
        dial.tune(lineup.current());
        lineup.changeGroup(1);
        lineup.move(1);
        assertNotSame(dial.station(), lineup.current());
        assertEquals("nba", dial.station().id);
        dial.restore();
        assertEquals("Sports", Lineup.GROUPS[lineup.group]);
        assertSame(dial.station(), lineup.current());
    }

    @Test public void surfingSkipsOnlyAfterEveryMirrorFailsAndAllowsExplicitRetry() throws Exception {
        JSONObject mirrored = item("second", 2, "News");
        mirrored.getJSONArray("streams").put("https://backup.example/live.m3u8");
        List<Channel> data = catalog(item("first", 1, "News"), mirrored, item("third", 3, "News"));
        Lineup guide = new Lineup(data, Collections.emptySet(), "first");
        StreamHealth health = new StreamHealth();
        LiveDial dial = new LiveDial(guide, "first", c -> health.unavailable(c.streams, 100));
        Channel second = guide.find("second");
        health.record(second.streams.get(0), StreamHealth.Result.FAILED, 0);
        assertSame(second, dial.nextBroadcast(1));
        assertEquals("first", dial.station().id);
        health.record(second.streams.get(1), StreamHealth.Result.FAILED, 0);
        dial.tune(dial.nextBroadcast(1));
        assertEquals("third", dial.station().id);
        assertEquals("first", dial.nextBroadcast(1).id);
        assertEquals("first", dial.nextBroadcast(-1).id);
        assertTrue(guide.number(2));
        dial.tune(guide.current());
        assertSame(second, dial.station());
    }

    @Test public void noHealthyNeighborKeepsTheCursorOnThePlayingStation() {
        LiveDial dial = new LiveDial(lineup, "nba", c -> !c.id.equals("nba"));
        assertNull(dial.nextBroadcast(-1));
        assertSame(dial.station(), lineup.current());
    }

    @Test public void lossOfSignalReturnsToLastGoodPictureWithoutStealingCursorOrLooping() throws Exception {
        List<Channel> data = catalog(item("one", 1, "News"), item("two", 2, "News"),
                item("three", 3, "Sports"), item("four", 4, "Sports"));
        Lineup guide = new Lineup(data, Collections.emptySet(), "two");
        LiveDial dial = new LiveDial(guide, "two", c -> false);
        dial.playing();
        dial.tune(guide.find("four"));
        guide.number(3);
        assertTrue(dial.recover(true));
        assertEquals("three", guide.current().id);
        assertEquals("two", dial.station().id);
        assertTrue(dial.recover(false));
        assertEquals("one", dial.station().id);
        assertSame(dial.station(), guide.current());
        assertFalse(dial.recover(false));
        dial.resetFailures();
        assertTrue(dial.recover(false));
    }

    @Test public void onlyExactLegacyAuthoritiesMayUseCleartext() {
        for (String authority : List.of("23.237.104.106:8080", "23.237.104.27:8080",
                "edge02.cdn.omxx.net", "122.55.252.134:8443")) {
            String url = "http://" + authority + "/live/index.m3u8";
            assertTrue(url, Channel.allowedManifest(url));
            assertFalse(Channel.allowedManifest(url + "?user=demo"));
            assertFalse(Channel.allowedManifest("http://user:pass@" + authority + "/live.m3u8"));
        }
        for (String host : List.of("unknown.example", "edge02.cdn.omxx.net.evil.example",
                "sub.edge02.cdn.omxx.net", "edge02.cdn.omxx.net:80", "23.237.104.106",
                "23.237.104.27:8081", "122.55.252.134:443")) {
            assertFalse(host, Channel.allowedManifest("http://" + host + "/index.m3u8"));
        }
        assertTrue(Channel.allowedManifest("https://cdn.example/live.m3u8?channel=123"));
    }

    @Test public void formatComesFromThePathForEveryMirror() throws Exception {
        String dash = "https://cdn.example/live/manifest.MPD?channel=21";
        String hls = "https://cdn.example/live/index.m3u8?other=.mpd";
        JSONObject station = item("mixed", 7, "News")
                .put("streams", new JSONArray().put(dash).put(hls));
        Channel parsed = catalog(station).get(0);
        assertEquals(List.of(dash, hls), parsed.streams);
        assertTrue(Channel.isDash(parsed.streams.get(0)));
        assertFalse(Channel.isDash(parsed.streams.get(1)));
        StreamHealth health = new StreamHealth();
        health.record(dash, StreamHealth.Result.FAILED, 0);
        assertFalse(Channel.isDash(health.ordered(parsed.streams, 1).get(0)));
        assertFalse(health.unavailable(parsed.streams, 1));
    }

    @Test public void dashStationsTuneAlongsideThePreviousHlsLineup() {
        for (int number : new int[] {61, 62, 69}) {
            assertTrue(lineup.number(number));
            assertTrue(Channel.isDash(lineup.current().streams.get(0)));
        }
        assertTrue(lineup.number(41));
        assertFalse(Channel.isDash(lineup.current().streams.get(0)));
    }

    @Test public void sessionBasedLinksAndInsecureDashAreNotReusableSources() throws Exception {
        for (String url : List.of("http://edge02.cdn.omxx.net/live/index.mpd",
                "https://cdn.example/live.mpd?AuthInfo=demo",
                "https://cdn.example/live.mpd?channel=5&UserSessionId=demo",
                "https://cdn.example/live.mpd?%75serid=demo",
                "https://cdn.example/live.mpd?sessionId=demo",
                "https://cdn.example/live.m3u8?access_token=demo",
                "https://user:pass@cdn.example/live.mpd",
                "https://cdn.example/player?file=channel.mpd")) {
            assertFalse(url, Channel.allowedManifest(url));
            reject(item("demo", 5, "News").put("streams", new JSONArray().put(url)));
        }
        assertTrue(Channel.allowedManifest("https://cdn.example/live.mpd?channel=5"));
    }

    @Test public void androidSixDoesNotShowUnplayableLegacyFeeds() throws Exception {
        String oldFeed = "http://edge02.cdn.omxx.net/live/index.m3u8";
        JSONObject onlyLegacy = item("legacy", 1, "Sports").put("streams", new JSONArray().put(oldFeed));
        JSONObject mixed = item("mixed", 2, "News");
        mixed.getJSONArray("streams").put(oldFeed);
        String json = new JSONArray().put(onlyLegacy).put(mixed).toString();
        List<Channel> filtered = Channel.parse(json, false);
        assertEquals(1, filtered.size());
        assertEquals("mixed", filtered.get(0).id);
        assertEquals(1, filtered.get(0).streams.size());
        assertEquals(2, Channel.parse(json, true).size());
        assertThrows(IllegalArgumentException.class, () ->
                Channel.parse(new JSONArray().put(onlyLegacy).toString(), false));
    }

    @Test public void catalogsRejectUnexpectedFieldsOrMissingNativeSources() throws Exception {
        for (String field : List.of("youtube", "youtubeChannel", "embed", "web")) {
            reject(item("test", 1, "News").put(field, "obsolete"));
        }
        JSONObject station = item("test", 1, "News");
        station.remove("streams");
        reject(station);
        reject(station.put("streams", new JSONArray()));
        JSONArray mirrors = new JSONArray();
        for (int i = 0; i < 6; i++) mirrors.put("https://cdn.example/" + i + ".m3u8");
        reject(station.put("streams", mirrors));
        String url = "https://cdn.example/stream.m3u8";
        reject(station.put("streams", new JSONArray().put(url).put(url)));
    }

    @Test public void credentialsAndNonManifestSourcesInvalidateTheWholeCatalog() throws Exception {
        for (String url : List.of("http://cdn.example/stream.m3u8", "file:///sdcard/foo.m3u8",
                "https://user:pass@cdn.example/stream.m3u8", "https://user@cdn.example/stream.m3u8",
                "https://cdn.example/live.m3u8#fragment", "https://cdn.example/watch?v=1",
                "https://cdn.example/movie.mp4", "not a URL")) {
            JSONObject station = item("bad", 2, "Sports");
            station.getJSONArray("streams").put(url);
            reject(item("good", 1, "News"), station);
        }
    }

    @Test public void malformedCatalogsAndAmbiguousDialEntriesAreRejected() throws Exception {
        assertThrows(JSONException.class, () -> Channel.parse("not JSON"));
        reject();
        for (String group : List.of("Favorites", "All", "Other", "")) reject(item("test", 1, group));
        for (String id : List.of("", "SPACE HERE", "a/b", "Uppercase")) reject(item(id, 1, "News"));
        reject(item("first", 0, "News"));
        reject(item("first", 100, "News"));
        reject(item("first", 1, "News"), item("first", 2, "Sports"));
        reject(item("first", 1, "News"), item("second", 1, "Sports"));
    }

    private static JSONObject item(String id, int number, String group) throws JSONException {
        return new JSONObject().put("id", id).put("number", number).put("name", "Sample")
                .put("description", "Example broadcast").put("group", group)
                .put("streams", new JSONArray().put("https://cdn.example/" + number + ".m3u8"));
    }

    private static List<Channel> catalog(JSONObject... entries) throws JSONException {
        JSONArray json = new JSONArray();
        for (JSONObject entry : entries) json.put(entry);
        return Channel.parse(json.toString());
    }

    private static void reject(JSONObject... entries) {
        try {
            catalog(entries);
            fail("Bad catalog accepted");
        } catch (JSONException | IllegalArgumentException expected) {
            // Invalid catalogs must never replace the last usable lineup.
        }
    }
}
