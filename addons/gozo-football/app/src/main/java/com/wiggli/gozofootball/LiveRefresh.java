package com.wiggli.gozofootball;

/** Decide whether a scoreboard entry still needs live polling without relying on the device's calendar day. */
final class LiveRefresh {
    private static final long MINUTE_MS = 60_000L;
    private static final long EARLY_MS = 2 * MINUTE_MS;
    // Keep checking delayed kickoffs but stop eventually if the feed never changes a pre-match entry.
    private static final long DELAY_LIMIT_MS = 2 * 60 * MINUTE_MS;

    private LiveRefresh() {}

    static boolean shouldPoll(String state, long kickoff, boolean kickoffTbd, long now) {
        if ("in".equals(state)) return true;
        return "pre".equals(state) && !kickoffTbd && kickoff >= now - DELAY_LIMIT_MS && kickoff <= now + EARLY_MS;
    }
}
