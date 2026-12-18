package com.wiggli.gozofootball;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import java.util.Arrays;
import java.util.Collections;
import org.junit.Test;

public final class MatchdayFocusTest {
    @Test public void visibleMatchKeepsFocusEvenWhenItMoves() {
        assertEquals("b", MatchdayFocus.replacement("b", 1, Arrays.asList("b", "a", "c")));
    }
    @Test public void disappearedMatchMovesFocusToClosestAvailablePosition() {
        assertEquals("c", MatchdayFocus.replacement("b", 1, Arrays.asList("a", "c")));
        assertEquals("a", MatchdayFocus.replacement("c", 2, Collections.singletonList("a")));
    }
    @Test public void emptyListReturnsFocusToHeaderThroughCaller() {
        assertNull(MatchdayFocus.replacement("b", 1, Collections.emptyList()));
    }
}
