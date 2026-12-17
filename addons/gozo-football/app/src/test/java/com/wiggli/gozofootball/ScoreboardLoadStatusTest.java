package com.wiggli.gozofootball;

import static org.junit.Assert.assertEquals;
import org.junit.Test;

public final class ScoreboardLoadStatusTest {
    @Test
    public void openingDetailsDoesNotEraseWarningsFromTheMatchList() {
        ScoreboardLoadStatus status = new ScoreboardLoadStatus();
        status.requestFailed();
        status.finishList();
        status.cancelLoad();
        assertEquals(1, status.displayedFailures());
    }

    @Test
    public void onlyCompletedReplacementChangesTheWarning() {
        ScoreboardLoadStatus status = new ScoreboardLoadStatus();
        status.requestFailed();
        status.finishList();
        status.cancelLoad();
        status.requestFailed();
        status.requestFailed();
        assertEquals(1, status.displayedFailures());
        status.cancelLoad();
        status.finishList();
        assertEquals(0, status.displayedFailures());
    }

    @Test
    public void switchingListsDoesNotCarryThePreviousDateOrTeamWarning() {
        ScoreboardLoadStatus status = new ScoreboardLoadStatus();
        status.requestFailed();
        status.finishList();
        status.cancelLoad();
        status.clearList();
        assertEquals(0, status.displayedFailures());
    }
}
