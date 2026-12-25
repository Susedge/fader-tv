package ph.fader.tv;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class StreamAttemptsTest {
    @Test public void singleSourceGetsOneDelayedRetry() {
        StreamAttempts attempts = new StreamAttempts(1);
        assertTrue(attempts.nextDelayMs() > 0);
        assertEquals(0, attempts.index());
        assertEquals(StreamAttempts.EXHAUSTED, attempts.nextDelayMs());
    }

    @Test public void triesAlternateBeforeBackingOffAndStopsAfterTwoPasses() {
        StreamAttempts attempts = new StreamAttempts(2);
        assertEquals(0, attempts.index());
        assertEquals(0, attempts.nextDelayMs());
        assertEquals(1, attempts.index());
        assertTrue(attempts.nextDelayMs() > 0);
        assertEquals(0, attempts.index());
        assertEquals(0, attempts.nextDelayMs());
        assertEquals(1, attempts.index());
        assertEquals(StreamAttempts.EXHAUSTED, attempts.nextDelayMs());
    }

    @Test public void recoveredChannelGetsFreshBudgetWithoutChangingSource() {
        StreamAttempts attempts = new StreamAttempts(2);
        attempts.nextDelayMs();
        attempts.nextDelayMs();
        attempts.nextDelayMs();
        attempts.markStable();
        assertEquals(1, attempts.index());
        assertEquals(0, attempts.nextDelayMs());
        assertEquals(0, attempts.index());
        assertTrue(attempts.nextDelayMs() > 0);
    }
}
