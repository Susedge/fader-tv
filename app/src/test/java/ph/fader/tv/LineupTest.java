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
import java.util.List;

import static org.junit.Assert.*;

public class LineupTest {
    private String json;
    private List<Channel> channels;
    private Lineup lineup;

    @Before public void setUp() throws Exception {
        json = new String(Files.readAllBytes(Paths.get("src/main/assets/channels.json")), StandardCharsets.UTF_8);
        channels = Channel.parse(json);
        lineup = new Lineup(channels, Collections.emptySet(), "deleted-station");
    }

    @Test public void bundledChannelsIncludePhilippineAndInternationalOptions() {
        assertEquals("kapamilya", lineup.current().id);
        assertTrue(lineup.find("tv5").embeddedOnly());
        assertTrue(lineup.find("gma").embeddedOnly());
        assertFalse(lineup.find("filamtv").embeddedOnly());
        assertTrue(lineup.find("dw").streams.size() > 1);
        assertFalse(lineup.find("living-asia").embeddedOnly());
    }

    @Test public void restoresLastChannelAndWraps() {
        Lineup restored = new Lineup(channels, Collections.singleton("gma"), "gma");
        assertEquals(7, restored.current().number);
        lineup.move(-1);
        assertSame(channels.get(channels.size() - 1), lineup.current());
        lineup.move(1);
        assertSame(channels.get(0), lineup.current());
    }

    @Test public void everyBundledCategoryIsReachableAndWrapsBackToAll() {
        assertTrue(channels.size() >= 50);
        assertTrue(channels.size() <= 99);
        assertTrue(lineup.find("abc-us").name.contains("News"));
        assertEquals("News", lineup.find("abc-us").group);
        assertTrue(lineup.find("abc-us").embeddedOnly());
        assertEquals("https://www.youtube.com/@ABCNews/live", lineup.find("abc-us").youtube);
        assertFalse(lineup.find("cartoon-network").embeddedOnly());
        assertFalse(lineup.find("cartoon-network").youtube.isEmpty());
        int visited = 0;
        for (int group = 1; group < Lineup.FAVORITES; group++) {
            lineup.changeGroup(1);
            String category = Lineup.GROUPS[group];
            assertNotNull(category, lineup.current());
            for (Channel c : lineup.visible) assertEquals(category, c.group);
            visited += lineup.visible.size();
        }
        assertEquals(channels.size(), visited);
        lineup.changeGroup(1);
        assertNull(lineup.current());
        lineup.page(1);
        assertEquals(0, lineup.index);
        lineup.changeGroup(1);
        assertEquals(0, lineup.group);
        assertEquals(channels, lineup.visible);
    }

    @Test public void pageKeysMoveByOneScreenAndStopAtEdges() {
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

    @Test public void legacyCatalogAndFavoritesStillWorkAfterUpgrade() throws Exception {
        JSONObject old = new JSONArray(json).getJSONObject(0);
        old.put("id", "living-asia").put("group", "Explore").put("number", 70);
        List<Channel> parsed = Channel.parse(new JSONArray().put(old).toString());
        Lineup restored = new Lineup(parsed, Collections.singleton("living-asia"), "living-asia");
        restored.changeGroup(-1);
        assertEquals("Documentaries", restored.current().group);
        assertEquals(70, restored.current().number);
    }

    @Test public void onlySupportedGroupsAndOfficialYouTubePathsAreAccepted() throws Exception {
        JSONObject item = new JSONArray(json).getJSONObject(0);
        item.put("youtube", "https://www.youtube.com/@cartoonnetworkasia/videos");
        JSONArray catalog = new JSONArray().put(item);
        assertTrue(Channel.parse(catalog.toString()).get(0).embeddedOnly());
        for (String group : new String[]{"Favorites", "All", "Other", ""}) {
            item.put("group", group);
            reject(catalog.toString());
        }
        item.put("group", "Cartoons").put("youtube", "https://www.youtube.com/@evil/videos?url=https://example.com");
        reject(catalog.toString());
    }

    @Test public void favoriteRemovalKeepsSelectionInBounds() {
        lineup.number(7);
        assertTrue(lineup.toggleFavorite());
        lineup.number(50);
        lineup.toggleFavorite();
        lineup.changeGroup(-1);
        assertEquals("Favorites", Lineup.GROUPS[lineup.group]);
        assertEquals(50, lineup.current().number);
        assertFalse(lineup.toggleFavorite());
        assertEquals(7, lineup.current().number);
        lineup.toggleFavorite();
        lineup.move(-1);
        assertNull(lineup.current());
        lineup.changeGroup(1);
        assertNotNull(lineup.current());
    }

    @Test public void numericTuneEscapesFilterOnlyWhenNeeded() {
        lineup.changeGroup(1);
        assertTrue(lineup.number(5));
        assertEquals(1, lineup.group);
        assertFalse(lineup.number(0));
        assertEquals(5, lineup.current().number);
        assertTrue(lineup.number(51));
        assertEquals(0, lineup.group);
        assertEquals("dw", lineup.current().id);
    }

    @Test public void invalidRemoteLineupsAreRejected() throws Exception {
        JSONArray list = new JSONArray(json);
        JSONObject item = list.getJSONObject(0);
        reject("[]");
        reject("not JSON");
        reject(new JSONArray().put(item).put(item).toString());
        item.put("youtube", "https://www.youtube.com.example.org/@tv/live");
        reject(list.toString());
        item.remove("youtube");
        reject(list.toString());
        for (String url : new String[]{"http://host/stream.m3u8", "file:///sdcard/foo.m3u8",
                "https://user:pass@host/stream.m3u8", "https://site/watch?v=1"}) {
            item.put("streams", new JSONArray().put(url));
            reject(list.toString());
        }
    }

    private void reject(String candidate) {
        try {
            Channel.parse(candidate);
            fail("Bad catalog accepted");
        } catch (JSONException | IllegalArgumentException expected) {
            // Keep last known good data.
        }
    }

    @Test public void youtubeTargetsArePlayerIdentifiersOnly() throws Exception {
        for (Channel c : channels) {
            if (c.youtube.isEmpty()) assertEquals("", c.embedTarget());
            else assertTrue(c.id, c.embedTarget().matches(
                    "[A-Za-z0-9_-]{11}|live_stream\\?channel=UC[A-Za-z0-9_-]{22}|videoseries\\?list=UU[A-Za-z0-9_-]{22}"));
        }
        assertEquals("UxQZ1yOqbQE", lineup.find("untv").embedTarget());
        assertTrue(lineup.find("ptv").embedTarget().startsWith("videoseries?list=UU"));
        assertTrue(lineup.find("gma").embedTarget().startsWith("live_stream?channel=UC"));
        JSONObject item = new JSONArray(json).getJSONObject(0);
        item.put("youtubeChannel", "UCinvalid&origin=https://other.site");
        reject(new JSONArray().put(item).toString());
    }

    @Test public void screenAlwaysHasADirectStationEvenWhenTheLastWasExternal() throws Exception {
        assertEquals(channels.size(), Sources.usable(json).size());
        String embeddedOnly = new JSONArray().put(new JSONArray(json).getJSONObject(0)).toString();
        assertThrows(IllegalArgumentException.class, () -> Sources.usable(embeddedOnly));
        LiveDial dial = new LiveDial(lineup, "gma", c -> false);
        assertEquals("cltv36", dial.station().id);
        assertSame(dial.station(), lineup.current());
        assertNotNull(new LiveDial(lineup, "", c -> true).station());
        lineup.favorites.add("cartoon-network");
        assertEquals(80, new LiveDial(lineup, "", c -> false).station().number);
        assertEquals(51, new LiveDial(lineup, "dw", c -> false).station().number);
    }

    @Test public void browsingDoesNotRetuneAndBackRestoresPictureAndGroup() {
        LiveDial dial = new LiveDial(lineup, "cltv36", c -> false);
        lineup.changeGroup(1);
        lineup.number(15);
        dial.tune(lineup.current());
        lineup.changeGroup(1);
        lineup.move(2);
        assertEquals(15, dial.station().number);
        dial.restore();
        assertEquals("Philippines", Lineup.GROUPS[lineup.group]);
        assertSame(dial.station(), lineup.current());
        assertThrows(IllegalArgumentException.class, () -> dial.tune(lineup.find("gma")));
    }

    @Test public void surfingWrapsWithoutStoppingOnReplaysOrFailedBroadcasts() {
        LiveDial dial = new LiveDial(lineup, "cartoon-network", c -> c.number == 84);
        assertEquals(81, dial.nextBroadcast(1, false).number);
        assertEquals(82, dial.nextBroadcast(1, true).number);
        assertEquals(83, dial.nextBroadcast(1, true).number);
        assertEquals(85, dial.nextBroadcast(1, true).number);
        dial.restore();
        Channel initial = dial.station();
        int broadcasts = 0;
        for (Channel c : channels) if (c.broadcast() && c.number != 84) broadcasts++;
        for (int i = 0; i < broadcasts; i++) {
            Channel next = dial.nextBroadcast(1, true);
            assertTrue(next.broadcast());
            assertNotEquals(84, next.number);
        }
        assertSame(initial, lineup.current());
        assertSame(initial, dial.station());
    }

    @Test public void embeddedBroadcastsCanTuneEachOtherAndBackKeepsTheLastDirectStation() {
        LiveDial dial = new LiveDial(lineup, "cltv36", c -> false);
        lineup.number(2);
        assertEquals(5, dial.nextBroadcast(1, true).number);
        assertEquals(7, dial.nextBroadcast(1, true).number);
        assertEquals(5, dial.nextBroadcast(-1, true).number);
        dial.restore();
        assertEquals(36, lineup.current().number);
    }

    @Test public void lossOfSignalRecoversWithoutStealingTheGuideCursorOrLooping() {
        LiveDial dial = new LiveDial(lineup,"dw", c -> false);
        dial.playing();
        dial.tune(lineup.find("inc-tv"));
        lineup.number(7);
        assertTrue(dial.recover(true));
        assertEquals(7, lineup.current().number);
        assertEquals("dw", dial.station().id);
        assertTrue(dial.recover(false));
        assertEquals("cltv36", dial.station().id);
        assertFalse(dial.recover(false));
    }

    @Test public void removingTheOnlyLiveFavoriteDoesNotStrandTheRemote() {
        LiveDial dial = new LiveDial(lineup,"cltv36", c -> false);
        lineup.toggleFavorite();
        lineup.favorites.add("ptv");
        lineup.changeGroup(-1);
        dial.tune(lineup.current());
        assertNull(dial.nextBroadcast(1, false));
        lineup.toggleFavorite();
        dial.restore();
        assertEquals(0, lineup.group);
        assertEquals(36, lineup.current().number);
        assertNotNull(dial.nextBroadcast(-1, false));
    }
}
