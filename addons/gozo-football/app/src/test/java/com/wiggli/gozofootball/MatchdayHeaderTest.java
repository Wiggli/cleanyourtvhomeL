package com.wiggli.gozofootball;

import static org.junit.Assert.assertEquals;
import java.time.LocalDate;
import org.junit.Test;

public final class MatchdayHeaderTest {
    @Test public void showsRelativeAndAbsoluteDatesWithoutAnotherDateStrip() {
        LocalDate today = LocalDate.of(2026, 12, 18);
        assertEquals("Today · Friday, 18 December", MatchdayHeader.date(today, today));
        assertEquals("Yesterday · Thursday, 17 December", MatchdayHeader.date(today.minusDays(1), today));
        assertEquals("Tomorrow · Saturday, 19 December", MatchdayHeader.date(today.plusDays(1), today));
        assertEquals("Sunday, 20 December", MatchdayHeader.date(today.plusDays(2), today));
    }

    @Test public void centralValueUsesKickoffOrScoreWithNoInventedResults() {
        assertEquals("18:30", MatchdayHeader.fixtureMain("pre", "18:30", "18:30", "0", "0"));
        assertEquals("0 : 1", MatchdayHeader.fixtureMain("in", "18:30", "Live", "0", "1"));
        assertEquals("—", MatchdayHeader.fixtureMain("post", "18:30", "Ended", "", ""));
    }
    @Test public void delayedAndCancelledKickoffsNeverPresentAnUnconfirmedTime() {
        assertEquals("Postponed", MatchdayHeader.fixtureMain("pre", "18:30", "Postponed", "", ""));
        assertEquals("Cancelled", MatchdayHeader.fixtureMain("pre", "18:30", "Cancelled", "", ""));
        assertEquals("Kickoff TBD", MatchdayHeader.fixtureMain("pre", "TBD", "TBD", "", ""));
    }
}
