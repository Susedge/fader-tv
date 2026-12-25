package ph.fader.tv;

/** Try each mirror immediately, then give a short network interruption one more pass. */
final class StreamAttempts {
    static final int EXHAUSTED = -1;
    private final int count;
    private int index;
    private int failures;

    StreamAttempts(int count) {
        if (count < 1) throw new IllegalArgumentException("No streams");
        this.count = count;
    }

    int index() {
        return index;
    }

    int nextDelayMs() {
        if (++failures >= count * 2) return EXHAUSTED;
        index = (index + 1) % count;
        return failures == count ? 2000 : 0;
    }

    // Reset only after sustained playback, not every time a broken stream renders one frame.
    void markStable() {
        failures = 0;
    }
}
