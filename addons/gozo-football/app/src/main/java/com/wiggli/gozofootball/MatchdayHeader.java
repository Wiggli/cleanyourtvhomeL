package com.wiggli.gozofootball;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

final class MatchdayHeader {
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("EEEE, d MMMM", Locale.ENGLISH);
    private MatchdayHeader() {}

    static String date(LocalDate date, LocalDate today) {
        String formatted = DAY.format(date);
        if (date.equals(today)) return "Today · " + formatted;
        if (date.equals(today.minusDays(1))) return "Yesterday · " + formatted;
        if (date.equals(today.plusDays(1))) return "Tomorrow · " + formatted;
        return formatted;
    }

    static String fixtureMain(String state, String kickoff, String phase, String home, String away) {
        if ("pre".equals(state)) {
            if (!phase.equals(kickoff)) return phase;
            return "TBD".equals(kickoff) ? "Kickoff TBD" : kickoff;
        }
        String left = MatchRowText.score(state, home);
        String right = MatchRowText.score(state, away);
        if (left.equals(MatchRowText.MISSING_SCORE) && right.equals(MatchRowText.MISSING_SCORE)) return left;
        return left + " : " + right;
    }
    static String fixtureStatus(String state, String kickoff, String phase, String main) {
        if ("pre".equals(state)) return main.equals(kickoff) ? "Kickoff" : "";
        return phase.equals(main) ? "" : phase;
    }

    static String fixtureLeague(String league, boolean leagueAlreadySelected, boolean favourite) {
        if (leagueAlreadySelected) return favourite ? "★ Favourite" : "";
        return favourite ? "★ " + league : league;
    }
}
