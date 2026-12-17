package com.wiggli.gozofootball;

/** Compact, unambiguous scoreboard labels; unusual competition states remain visible. */
final class MatchRowText {
    static final String MISSING_SCORE = "—";

    private MatchRowText() {}

    static String phase(String state, String detail, String kickoff) {
        String text = detail == null ? "" : detail.trim();
        if ("in".equals(state)) {
            if (text.isEmpty() || "live".equalsIgnoreCase(text)) return "Live";
            if ("HT".equalsIgnoreCase(text) || "Halftime".equalsIgnoreCase(text) || "Half time".equalsIgnoreCase(text)
                    || "Half-time".equalsIgnoreCase(text)) return "Half-time";
            return text.matches("\\d{1,3}(?:\\s*\\+\\s*\\d{1,2})?[′']?") ? "Live · " + text : text;
        }
        if ("post".equals(state)) {
            if (text.isEmpty()) return "Ended";
            if ("FT".equalsIgnoreCase(text) || "Final".equalsIgnoreCase(text)
                    || "Full time".equalsIgnoreCase(text) || "Full-time".equalsIgnoreCase(text)) return "Full-time";
        }
        if (!text.isEmpty()) return text;
        return "pre".equals(state) ? kickoff : "Status unavailable";
    }

    static String score(String state, String score) {
        if ("pre".equals(state)) return "";
        return score == null || score.trim().isEmpty() ? MISSING_SCORE : score.trim();
    }
}
