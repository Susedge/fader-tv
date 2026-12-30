package ph.fader.tv;

import org.junit.Test;

import static org.junit.Assert.*;
import static ph.fader.tv.GuideLayout.*;

public final class GuideLayoutTest {
    @Test public void swipesClampAtBothEndsAndSnapToTheRowsUsedForTaps() {
        for (int count : new int[]{0, 1, 5, 6, 7, 77}) {
            int pages = Math.max(0, count - Lineup.PAGE_SIZE);
            assertEquals(0, clampScroll(-320, count), 0);
            assertEquals(pages * PITCH, clampScroll(5000, count), 0);
            for (int index = 0; index < Math.max(count, 1); index++) {
                assertEquals(index, scrollIndex(first(index, count) * PITCH, index, count));
                for (int row = 0; row <= pages; row++) {
                    int selected = scrollIndex((row + .4f) * PITCH, index, count);
                    assertEquals(row, first(selected, count));
                    assertEquals(count == 0 ? NONE : row, hit(200, LIST_TOP + 20, selected, count));
                }
            }
        }
        assertEquals(0, scrollIndex(-PITCH, 12, 77));
        assertEquals(76, scrollIndex(100 * PITCH, 12, 77));
    }

    @Test public void everyVisibleRowTargetsItsRealStationAtAnyScrollOffset() {
        for (int total : new int[]{1, 3, 6, 7, 15, 76, 99}) {
            for (int selected = 0; selected < total; selected++) {
                int start = first(selected, total);
                assertTrue(selected >= start && selected < start + Lineup.PAGE_SIZE);
                for (int i = 0; i < Lineup.PAGE_SIZE; i++) {
                    int expected = start + i < total ? start + i : NONE;
                    assertEquals(expected, hit(200, rowY(i) + ROW_HEIGHT / 2f, selected, total));
                }
            }
        }
    }

    @Test public void controlsHaveDistinctTargetsAndLeaveTheListAlone() {
        assertEquals(PREVIOUS, hit(333,97,0,10));
        assertEquals(NEXT, hit(383,97,0,10));
        assertEquals(WATCH, hit(110,478,0,10));
        assertEquals(FAVORITE, hit(190,478,0,10));
        assertEquals(BACK, hit(364,478,0,10));
        assertEquals(BACK, hit(724,230,0,10));
        assertEquals(NONE, hit(150,55,0,10));
        assertEquals(NONE, hit(388,443,0,10));
        assertTrue(rowY(Lineup.PAGE_SIZE - 1) + ROW_HEIGHT < FOOTER);
    }

    @Test public void emptyGroupsHaveNoHiddenWatchOrFavoriteAction() {
        assertEquals(BACK, hit(88,478,0,0));
        assertEquals(NONE, hit(270,478,0,0));
        assertEquals(NONE, hit(200,230,0,0));
        assertEquals(NEXT, hit(385,91,0,0));
    }

    @Test public void aHiddenBannerNeverChangesChannel() {
        assertEquals(SHOW, bannerHit(676,461,false));
        assertEquals(SHOW, bannerHit(725,461,false));
        assertEquals(CHANNEL_DOWN, bannerHit(676,461,true));
        assertEquals(CHANNEL_UP, bannerHit(725,461,true));
        assertEquals(SHOW, bannerHit(826,461,true));
    }
}
