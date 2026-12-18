package com.wiggli.gozofootball;

import static org.junit.Assert.assertEquals;
import org.junit.Test;

public final class FormResultTest {
    @Test public void showsTheFeaturedClubsGoalsFirstEvenAwayFromHome() {
        assertEquals("2 – 0", FormResult.score(5, 5, 7, "2", "0"));
        assertEquals("0 – 2", FormResult.score(7, 5, 7, "2", "0"));
    }

    @Test public void neverInventsScoresOrOutcomes() {
        assertEquals("", FormResult.score(3, 5, 7, "2", "0"));
        assertEquals("", FormResult.score(7, 5, 7, "2", ""));
        assertEquals("", FormResult.outcome(""));
        assertEquals("Drew", FormResult.outcome("D"));
        assertEquals("Won", FormResult.outcome("W"));
        assertEquals("Lost", FormResult.outcome("L"));
    }
}
