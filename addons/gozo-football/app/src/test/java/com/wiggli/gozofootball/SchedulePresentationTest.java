package com.wiggli.gozofootball;

import static org.junit.Assert.assertEquals;
import java.time.LocalDate;
import org.junit.Test;

public class SchedulePresentationTest {
    @Test public void relativeDayStillDisplaysTheCalendarDateAcrossMonths() {
        LocalDate today = LocalDate.of(2026, 12, 31);
        assertEquals("Today · Thu, 31 Dec", SchedulePresentation.dayLabel(today, today));
        assertEquals("Tomorrow · Fri, 1 Jan", SchedulePresentation.dayLabel(today.plusDays(1), today));
        assertEquals("Yesterday · Wed, 30 Dec", SchedulePresentation.dayLabel(today.minusDays(1), today));
        assertEquals("Sat, 2 Jan", SchedulePresentation.dayLabel(today.plusDays(2), today));
    }

    @Test public void aFailedFetchIsNotAClaimThereAreNoFixtures() {
        assertEquals("No fixtures loaded for this view.", SchedulePresentation.empty(true, true));
        assertEquals("No results loaded for this view.", SchedulePresentation.empty(false, true));
        assertEquals("No upcoming fixtures found.", SchedulePresentation.empty(true, false));
        assertEquals("No recent results found.", SchedulePresentation.empty(false, false));
    }
}
