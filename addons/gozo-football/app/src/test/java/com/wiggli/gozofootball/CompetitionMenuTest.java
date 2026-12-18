package com.wiggli.gozofootball;

import static org.junit.Assert.*;
import java.util.*;
import org.junit.Test;

public final class CompetitionMenuTest {
    @Test public void menuOrderDoesNotDependOnFeedOrder() {
        Set<String> slugs = new TreeSet<>();
        for (FootballConfig.Competition league : FootballConfig.COMPETITIONS) {
            assertTrue(slugs.add(league.slug));
            assertTrue(CompetitionMenu.badge(league.slug) < 0);
        }
        assertEquals(18, slugs.size());
        Map<String, String> menu = CompetitionMenu.sections(slugs);
        assertEquals(slugs, menu.keySet());
        assertEquals(Arrays.asList("uefa.champions", "uefa.europa", "uefa.europa.conf"),
                new ArrayList<>(menu.keySet()).subList(0, 3));
        assertEquals("Malta", menu.get("mlt.1"));
        assertFalse(menu.containsValue("Other competitions"));
    }

    @Test public void extraLeaguesStayReachable() {
        Map<String, String> menu = CompetitionMenu.sections(
                new LinkedHashSet<>(Arrays.asList("custom", "uefa.champions")));
        assertEquals("uefa.champions", menu.keySet().iterator().next());
        assertEquals("Other competitions", menu.get("custom"));
    }
}
