package ph.fader.tv;

/** Shared 960 × 540 design coordinates for drawing and TV pointer hit testing. */
final class GuideLayout {
    static final int NONE = -1, PREVIOUS = -2, NEXT = -3, WATCH = -4, FAVORITE = -5,
            BACK = -6, SHOW = -7, CHANNEL_UP = -8, CHANNEL_DOWN = -9;
    static final int LEFT = 26, TOP = 20, RIGHT = 426, BOTTOM = 520;
    static final int LIST_TOP = 128, PITCH = 51, ROW_HEIGHT = 48;
    static final int FOOTER = 457, BUTTON_HEIGHT = 42;
    static final int ACTION_X = 44, ACTION_END = 155;
    static final int SAVE_X = 163, SAVE_END = 308;
    static final int CLOSE_X = 316, CLOSE_END = 408;

    static int first(int index, int count) {
        return Math.max(0, Math.min(index - 2, count - Lineup.PAGE_SIZE));
    }

    static int rowY(int slot) {
        return LIST_TOP + slot * PITCH;
    }

    // Nonnegative results refer to a station in the visible group, not a channel number.
    static int hit(float x, float y, int index, int count) {
        if (x < LEFT || x > RIGHT || y < TOP || y > BOTTOM) return BACK;
        if (y >= 73 && y < 121 && x >= 303 && x < 415) return x < 359 ? PREVIOUS : NEXT;
        if (y >= FOOTER - 4 && y <= FOOTER + BUTTON_HEIGHT + 4) {
            if (x >= ACTION_X - 4 && x < ACTION_END + 4) return count == 0 ? BACK : WATCH;
            if (x >= SAVE_X - 4 && x < SAVE_END + 4 && count > 0) return FAVORITE;
            if (x >= CLOSE_X - 4 && x < CLOSE_END + 4) return BACK;
        }
        if (x >= 40 && x < 410 && y >= LIST_TOP && y < LIST_TOP + PITCH * Lineup.PAGE_SIZE) {
            int position = first(index, count) + (int) ((y - LIST_TOP) / PITCH);
            if (position < count) return position;
        }
        return NONE;
    }

    static int bannerHit(float x, float y, boolean shown) {
        if (shown && y >= 433 && y < 492 && x >= 648 && x < 754) {
            return x < 701 ? CHANNEL_DOWN : CHANNEL_UP;
        }
        return SHOW;
    }

    private GuideLayout() {}
}
