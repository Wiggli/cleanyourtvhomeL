package com.wiggli.gozofootball;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

final class SchedulePresentation {
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("EEE, d MMM", Locale.ENGLISH);

    private SchedulePresentation() {}

    static String dayLabel(LocalDate day, LocalDate today) {
        String date = DATE.format(day);
        if (day.equals(today)) return "Today · " + date;
        if (day.equals(today.plusDays(1))) return "Tomorrow · " + date;
        if (day.equals(today.minusDays(1))) return "Yesterday · " + date;
        return date;
    }

    static String empty(boolean upcoming, boolean partialFailure) {
        if (partialFailure) return upcoming
                ? "No fixtures loaded for this view." : "No results loaded for this view.";
        return upcoming ? "No upcoming fixtures found." : "No recent results found.";
    }
}
