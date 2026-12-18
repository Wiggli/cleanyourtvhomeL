package com.wiggli.gozofootball;

import org.junit.Test;
import static org.junit.Assert.*;

public class MatchFilterTest {
    @Test public void restrictsOnlyKnownPhasesAndKeepsUnknownGamesInAll() {
        for (String phase : new String[]{"pre", "in", "post", "unknown"}) {
            assertTrue(MatchFilter.ALL.includes(phase));
            assertEquals("in".equals(phase), MatchFilter.LIVE.includes(phase));
            assertEquals("pre".equals(phase), MatchFilter.UPCOMING.includes(phase));
            assertEquals("post".equals(phase), MatchFilter.RESULTS.includes(phase));
        }
    }
}
