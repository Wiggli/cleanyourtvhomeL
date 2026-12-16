package com.gathin.tvhome;

import java.util.List;
import java.util.Objects;

/** Pure parsing rules for the local-only Stremio preview shelf. */
final class StremioMovieSource {
    static final String PACKAGE = "com.stremio.one";
    // Android TV program types: movie, TV series, season, episode.

    private StremioMovieSource() { }

    enum ViewState { MISSING_APP, NEEDS_PERMISSION, UNAVAILABLE, EMPTY, MOVIES }

    static ViewState state(boolean appInstalled, boolean allowed, boolean accessible, boolean hasMovies) {
        if (!appInstalled) return ViewState.MISSING_APP;
        if (!allowed) return ViewState.NEEDS_PERMISSION;
        if (!accessible) return ViewState.UNAVAILABLE;
        return hasMovies ? ViewState.MOVIES : ViewState.EMPTY;
    }

    static final class FocusAnchor {
        final long id;
        final int index;

        FocusAnchor(long id, int index) {
            this.id = id;
            this.index = index;
        }
    }

    /** Keep the item if it still exists; if removed, stay near its previous position. */
    static int focusIndex(List<Movie> visible, FocusAnchor previous) {
        if (visible == null || visible.isEmpty()) return -1;
        if (previous == null) return 0;
        for (int i = 0; i < visible.size(); i++) {
            if (visible.get(i).id == previous.id) return i;
        }
        return Math.max(0, Math.min(previous.index, visible.size() - 1));
    }

    static final class Movie {
        final long id;
        final String title;
        final String poster;
        final String intent;

        Movie(long id, String title, String poster, String intent) {
            this.id = id;
            this.title = title;
            this.poster = poster;
            this.intent = intent;
        }

        @Override public boolean equals(Object other) {
            if (!(other instanceof Movie)) return false;
            Movie movie = (Movie) other;
            return id == movie.id && Objects.equals(title, movie.title)
                    && Objects.equals(poster, movie.poster) && Objects.equals(intent, movie.intent);
        }

        @Override public int hashCode() {
            return Objects.hash(id, title, poster, intent);
        }
    }

    static boolean isStremioVideo(String publisher, String type) {
        return PACKAGE.equals(publisher) && ("0".equals(type) || "1".equals(type) || "2".equals(type) || "3".equals(type));
    }

    static boolean isMovieLink(String scheme, String host, String userInfo) {
        if (userInfo != null) return false;
        if ("stremio".equalsIgnoreCase(scheme)) return true;
        return "https".equalsIgnoreCase(scheme) && ("app.strem.io".equalsIgnoreCase(host)
                || "www.stremio.com".equalsIgnoreCase(host) || "stremio.com".equalsIgnoreCase(host));
    }

    /** Only public Stremio catalogue images; no URLs with credentials, custom paths or tracking. */
    static String publicArtworkUrl(String raw) {
        if (raw == null || raw.length() > 256) return null;
        try {
            java.net.URI uri = new java.net.URI(raw);
            if (!"https".equalsIgnoreCase(uri.getScheme())
                    || !"images.metahub.space".equalsIgnoreCase(uri.getHost())
                    || uri.getRawUserInfo() != null || uri.getPort() != -1
                    || uri.getRawQuery() != null || uri.getRawFragment() != null) return null;
            java.util.regex.Matcher m = java.util.regex.Pattern.compile(
                    "/(poster|background)/(small|medium|large|original)/(tt[0-9]{1,14})/img")
                    .matcher(uri.getRawPath());
            if (!m.matches()) return null;
            return "https://images.metahub.space/" + m.group(1) + "/" + m.group(2) + "/" + m.group(3) + "/img";
        } catch (java.net.URISyntaxException ignored) {
            return null;
        }
    }

    static boolean isLocalPoster(String scheme, String authority) {
        return ("content".equalsIgnoreCase(scheme) && "android.media.tv".equals(authority))
                || ("android.resource".equalsIgnoreCase(scheme) && PACKAGE.equals(authority));
    }
}
