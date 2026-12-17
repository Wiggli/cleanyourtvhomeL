package com.wiggli.gozofootball;

/** Keeps the warning with its displayed list even while another match request is running. */
final class ScoreboardLoadStatus {
    private int loadingFailures;
    private int displayedFailures;

    void clearList() {
        displayedFailures = 0;
    }

    void cancelLoad() {
        loadingFailures = 0;
    }

    void requestFailed() {
        loadingFailures++;
    }

    void finishList() {
        displayedFailures = loadingFailures;
    }

    int displayedFailures() {
        return displayedFailures;
    }
}
