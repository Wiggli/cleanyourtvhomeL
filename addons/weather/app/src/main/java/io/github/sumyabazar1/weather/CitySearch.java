package io.github.sumyabazar1.weather;

/** Tracks the active query; repeated OK presses do not enqueue the same request. */
final class CitySearch {
    static final int DUPLICATE = -1;
    private int generation;
    private String pending;

    int start(String query) {
        if (query.equals(pending)) return DUPLICATE;
        pending = query;
        return ++generation;
    }

    void cancel() {
        pending = null;
        ++generation;
    }

    boolean complete(int attempt) {
        if (pending == null || generation != attempt) return false;
        pending = null;
        return true;
    }
}
