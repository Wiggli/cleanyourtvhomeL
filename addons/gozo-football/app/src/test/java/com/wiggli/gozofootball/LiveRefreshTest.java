package com.wiggli.gozofootball;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.time.Instant;

import org.junit.Test;

public final class LiveRefreshTest {
    private static final long KICKOFF = Instant.parse("2026-12-16T22:30:00Z").toEpochMilli();
    private static final long MINUTE = 60_000;

    @Test
    public void liveMatchKeepsUpdatingAfterMidnightInMalta() {
        long afterMidnightInMalta = Instant.parse("2026-12-16T23:15:00Z").toEpochMilli();
        assertTrue(LiveRefresh.shouldPoll("in", KICKOFF, false, afterMidnightInMalta));
        assertFalse(LiveRefresh.shouldPoll("post", KICKOFF, false, afterMidnightInMalta));
    }

    @Test
    public void delayedKickoffDoesNotGetStuckAtThePreviousFifteenMinuteLimit() {
        assertTrue(LiveRefresh.shouldPoll("pre", KICKOFF, false, KICKOFF + 16 * MINUTE));
        assertTrue(LiveRefresh.shouldPoll("pre", KICKOFF, false, KICKOFF + 120 * MINUTE));
        assertFalse(LiveRefresh.shouldPoll("pre", KICKOFF, false, KICKOFF + 121 * MINUTE));
    }

    @Test
    public void onlyKnownKickoffsAboutToStartArePolled() {
        assertFalse(LiveRefresh.shouldPoll("pre", KICKOFF, false, KICKOFF - 3 * MINUTE));
        assertTrue(LiveRefresh.shouldPoll("pre", KICKOFF, false, KICKOFF - 2 * MINUTE));
        assertFalse(LiveRefresh.shouldPoll("pre", KICKOFF, true, KICKOFF));
    }
}
