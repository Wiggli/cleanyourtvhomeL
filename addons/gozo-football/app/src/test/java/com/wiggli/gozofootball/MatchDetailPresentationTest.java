package com.wiggli.gozofootball;

import org.junit.Test;
import static org.junit.Assert.*;

public class MatchDetailPresentationTest {
    @Test public void upcomingAndTbdDoNotShowAResult() {
        MatchDetailPresentation regular = MatchDetailPresentation.from("pre", "0 – 0", "", false);
        assertEquals("vs", regular.score);
        assertEquals("Upcoming", regular.status);
        assertFalse(regular.live);
        assertEquals("Kickoff TBD", MatchDetailPresentation.from("pre", "", "", true).status);
    }

    @Test public void missingLiveScoreDoesNotLookUpcoming() {
        MatchDetailPresentation live = MatchDetailPresentation.from("in", "", "90+2'", false);
        assertEquals("—", live.score);
        assertEquals("Live · 90+2'", live.status);
        assertTrue(live.live);
        assertEquals("Live", MatchDetailPresentation.from("in", "", "", false).status);
    }

    @Test public void finalAndPostponedRemainDistinct() {
        MatchDetailPresentation ended = MatchDetailPresentation.from("post", "3 – 2", "FT", false);
        assertEquals("3 – 2", ended.score);
        assertEquals("Full-time", ended.status);
        assertFalse(ended.live);
        assertEquals("Postponed", MatchDetailPresentation.from("pre", "", "Postponed", true).status);
        assertEquals("Half-time", MatchDetailPresentation.from("in", "0 – 0", "Half time", false).status);
    }
}
