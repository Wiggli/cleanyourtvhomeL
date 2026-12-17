package com.wiggli.gozofootball;

import static org.junit.Assert.assertEquals;
import org.junit.Test;

public final class MatchRowTextTest {
    @Test public void upcomingUsesKickoffAndNeverShowsAPreMatchZero() {
        assertEquals("19:45", MatchRowText.phase("pre", "", "19:45"));
        assertEquals("", MatchRowText.score("pre", "0"));
    }

    @Test public void liveAndHalfTimeAreExplicit() {
        assertEquals("Live · 27′", MatchRowText.phase("in", "27′", "19:45"));
        assertEquals("Half-time", MatchRowText.phase("in", "HT", "19:45"));
        assertEquals("Live", MatchRowText.phase("in", "LIVE", "19:45"));
    }

    @Test public void finalAndExceptionalMatchStatesAreDistinct() {
        assertEquals("Full-time", MatchRowText.phase("post", "Final", "19:45"));
        assertEquals("Ended", MatchRowText.phase("post", "", "19:45"));
        assertEquals("Postponed", MatchRowText.phase("pre", "Postponed", "19:45"));
        assertEquals("AET", MatchRowText.phase("post", "AET", "19:45"));
        assertEquals("0", MatchRowText.score("post", "0"));
        assertEquals("—", MatchRowText.score("in", ""));
    }
}
