package io.github.sumyabazar1.weather;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public final class CitySearchTest {
    @Test
    public void aNewSearchDiscardsLateReplies() {
        CitySearch search = new CitySearch();
        int first = search.start("Luqa");
        int second = search.start("Victoria");
        assertFalse(search.complete(first));
        assertTrue(search.complete(second));
    }

    @Test
    public void aDismissedSearchCannotOpenResults() {
        CitySearch search = new CitySearch();
        int dismissed = search.start("Luqa");
        search.cancel();
        assertFalse(search.complete(dismissed));
        assertTrue(search.complete(search.start("Luqa")));
    }

    @Test
    public void repeatedRemotePressesDoNotQueueMoreSearchesButRetryIsAvailable() {
        CitySearch search = new CitySearch();
        int first = search.start("Luqa");
        assertEquals(CitySearch.DUPLICATE, search.start("Luqa"));
        assertTrue(search.complete(first));
        assertNotEquals(CitySearch.DUPLICATE, search.start("Luqa"));
    }
}
