package com.gathin.tvhome;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertFalse;

import com.gathin.tvhome.StremioMovieSource.Movie;
import com.gathin.tvhome.StremioMovieSource.ViewState;
import static org.junit.Assert.assertTrue;
import org.junit.Test;

import java.util.List;

public final class StremioMovieSourceTest {
    @Test public void honoursStremioMoviesSeriesSeasonsAndEpisodes() {
        for (String type : List.of("0", "1", "2", "3")) {
            assertTrue(StremioMovieSource.isStremioVideo("com.stremio.one", type));
            assertFalse(StremioMovieSource.isStremioVideo("another.app", type));
        }
        assertFalse(StremioMovieSource.isStremioVideo("com.stremio.one", "4"));
        assertFalse(StremioMovieSource.isStremioVideo("com.stremio.one", null));
    }

    @Test public void movieLinkRequiresStremioProtocolOrOfficialHttpsHost() {
        assertTrue(StremioMovieSource.isMovieLink("stremio", "detail", null));
        assertTrue(StremioMovieSource.isMovieLink("https", "app.strem.io", null));
        assertFalse(StremioMovieSource.isMovieLink("https", "app.strem.io.other.example", null));
        assertFalse(StremioMovieSource.isMovieLink("http", "app.strem.io", null));
        assertFalse(StremioMovieSource.isMovieLink("content", "android.media.tv", null));
        assertFalse(StremioMovieSource.isMovieLink("file", null, null));
        assertFalse(StremioMovieSource.isMovieLink("https", "app.strem.io", "user"));
    }

    @Test public void posterReadsStayInsideTheLocalProviderOrStremioResources() {
        assertTrue(StremioMovieSource.isLocalPoster("content", "android.media.tv"));
        assertTrue(StremioMovieSource.isLocalPoster("android.resource", "com.stremio.one"));
        assertFalse(StremioMovieSource.isLocalPoster("content", "another.provider"));
        assertFalse(StremioMovieSource.isLocalPoster("https", "images.metahub.space"));
        assertFalse(StremioMovieSource.isLocalPoster("file", null));
    }
    @Test public void artworkUsesOnlyCanonicalPublicStremioCatalogueImages() {
        assertEquals("https://images.metahub.space/poster/large/tt123/img",
                StremioMovieSource.publicArtworkUrl("https://images.metahub.space/poster/large/tt123/img"));
        assertEquals("https://images.metahub.space/background/medium/tt123/img",
                StremioMovieSource.publicArtworkUrl("https://images.metahub.space/background/medium/tt123/img"));
        for (String url : List.of("http://images.metahub.space/poster/medium/tt123/img",
                "https://images.metahub.space.evil/poster/medium/tt123/img",
                "https://images.metahub.space:8080/poster/medium/tt123/img",
                "https://user@images.metahub.space/poster/medium/tt123/img",
                "https://images.metahub.space/poster/medium/tt123/img?token=abc",
                "https://images.metahub.space/poster/medium/%74t123/img",
                "https://images.metahub.space/poster/medium/tt123/img#x",
                "https://images.metahub.space/private/tt123/img")) {
            assertEquals(null, StremioMovieSource.publicArtworkUrl(url));
        }
    }

    @Test public void distinguishesMissingAppDeniedPermissionProviderFailureAndEmptyShelf() {
        assertEquals(ViewState.MISSING_APP, StremioMovieSource.state(false, true, true, true));
        assertEquals(ViewState.NEEDS_PERMISSION, StremioMovieSource.state(true, false, true, true));
        assertEquals(ViewState.UNAVAILABLE, StremioMovieSource.state(true, true, false, false));
        assertEquals(ViewState.EMPTY, StremioMovieSource.state(true, true, true, false));
        assertEquals(ViewState.MOVIES, StremioMovieSource.state(true, true, true, true));
    }

    @Test public void returningToIdenticalMoviesKeepsTheSameSnapshot() {
        Movie saved = new Movie(16, "Title", null, "stremio://detail/movie/tt1");
        Movie original = new Movie(16, "Title", null, "stremio://detail/movie/tt1");
        assertEquals(saved, original);
        assertEquals(saved.hashCode(), original.hashCode());
        assertNotEquals(saved, new Movie(17, "Title", null, saved.intent));
        assertNotEquals(saved, new Movie(16, "New title", null, saved.intent));
        assertNotEquals(saved, new Movie(16, "Title", "poster", saved.intent));
        assertNotEquals(saved, new Movie(16, "Title", null, "stremio://detail/movie/tt2"));
    }
    @Test public void returningToRowSelectsTheSameMovieAfterReordering() {
        Movie a = new Movie(1, "A", null, null);
        Movie b = new Movie(2, "B", null, null);
        assertEquals(1, StremioMovieSource.focusIndex(List.of(b, a),
                new StremioMovieSource.FocusAnchor(1, 0)));
    }

    @Test public void removedMovieFallsBackToNearbyVisiblePosition() {
        List<Movie> items = List.of(new Movie(1, "A", null, null), new Movie(3, "C", null, null));
        assertEquals(1, StremioMovieSource.focusIndex(items, new StremioMovieSource.FocusAnchor(2, 1)));
        assertEquals(1, StremioMovieSource.focusIndex(items, new StremioMovieSource.FocusAnchor(4, 9)));
        assertEquals(0, StremioMovieSource.focusIndex(items, new StremioMovieSource.FocusAnchor(0, -1)));
    }

    @Test public void emptyAndNewRowsHavePredictableFocusTargets() {
        List<Movie> items = List.of(new Movie(1, "A", null, null));
        assertEquals(-1, StremioMovieSource.focusIndex(List.of(), null));
        assertEquals(0, StremioMovieSource.focusIndex(items, null));
    }
}
