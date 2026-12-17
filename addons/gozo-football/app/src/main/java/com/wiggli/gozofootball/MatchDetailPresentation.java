package com.wiggli.gozofootball;

/** The TV score header must never imply a match has a result when scores are missing. */
final class MatchDetailPresentation {
    final String score;
    final String status;
    final boolean live;

    private MatchDetailPresentation(String score, String status, boolean live) {
        this.score = score;
        this.status = status;
        this.live = live;
    }

    static MatchDetailPresentation from(String state, String feedScore, String feedStatus,
                                        boolean kickoffTbd) {
        boolean pre = "pre".equals(state);
        String status = MatchRowText.phase(state, feedStatus, kickoffTbd ? "Kickoff TBD" : "Upcoming");
        return new MatchDetailPresentation(pre ? "vs" : MatchRowText.score(state, feedScore),
                status, "in".equals(state));
    }
}
