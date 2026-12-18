package io.github.sumyabazar1.weather;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

import static org.junit.Assert.assertTrue;

/** The tables that turn Open-Meteo's numbers into words and colours. */
public class ForecastTest {
    @Test
    public void aqiBandsFollowTheUsScale() {
        assertEquals(0, Forecast.aqiBand(0));
        assertEquals(0, Forecast.aqiBand(50));
        assertEquals(1, Forecast.aqiBand(51));
        assertEquals(1, Forecast.aqiBand(100));
        assertEquals(2, Forecast.aqiBand(150));
        assertEquals(3, Forecast.aqiBand(151));
        assertEquals(4, Forecast.aqiBand(300));
        assertEquals(5, Forecast.aqiBand(500));
    }

    @Test
    public void onlyTheYellowBandGetsDarkText() {
        assertEquals(0xFF1A1A1A, Forecast.aqiTextColour(55));
        assertEquals(0xFFFFFFFF, Forecast.aqiTextColour(20));
        assertEquals(0xFFFFFFFF, Forecast.aqiTextColour(180));
    }

    @Test
    public void skyWordsAreAsFineAsTheCode() {
        assertEquals(R.string.sky_sunny, Forecast.sky(0, true));
        assertEquals(R.string.sky_clear, Forecast.sky(0, false));
        assertEquals(R.string.sky_partly_cloudy, Forecast.sky(2, true));
        assertEquals(R.string.sky_light_snow, Forecast.sky(71, true));
        assertEquals(R.string.sky_heavy_snow, Forecast.sky(75, true));
        assertEquals(R.string.sky_snow_showers, Forecast.sky(86, true));
        assertEquals(R.string.sky_thunderstorm, Forecast.sky(99, true));
        assertEquals(R.string.sky_cloudy, Forecast.sky(42, true));   // a code WMO does not use
    }

    @Test
    public void rainNearFreezingInDryAirIsSnow() {
        // The Ulaanbaatar blizzard: ICON said light rain (61) at 1.1 °C and 86 % humidity.
        assertEquals(71, Forecast.snowIfCold(61, 1.1, 86));
        assertEquals(73, Forecast.snowIfCold(63, 0.5, 80));
        assertEquals(75, Forecast.snowIfCold(82, -1, 90));
        // Warm rain stays rain; freezing rain stays freezing rain; dry codes are untouched.
        assertEquals(61, Forecast.snowIfCold(61, 6, 90));
        assertEquals(66, Forecast.snowIfCold(66, 0, 95));
        assertEquals(3, Forecast.snowIfCold(3, -5, 60));
    }

    @Test
    public void forecastDaysStayBetweenThreeAndSeven() {
        assertEquals(3, Forecast.forecastDays(3));
        assertEquals(7, Forecast.forecastDays(7));
        assertEquals(3, Forecast.forecastDays(0));
        assertEquals(7, Forecast.forecastDays(16));
    }

    @Test
    public void wetBulbMatchesStull() {
        // Stull (2011): 20 °C and 50 % give a wet-bulb of about 13.7 °C.
        assertEquals(13.7, Forecast.wetBulb(20, 50), 0.1);
        assertEquals(true, Forecast.wetBulb(1.1, 86) < 1.0);
    }

    @Test
    public void degreesRoundOnlyOnceInEitherUnit() {
        assertEquals(22, Forecast.degrees(21.6, false));
        assertEquals(71, Forecast.degrees(21.6, true));   // 70.88, not 22 °C rounded first (71.6 -> 72)
        assertEquals(32, Forecast.degrees(0, true));
        assertEquals(-40, Forecast.degrees(-40, true));
        assertEquals(212, Forecast.degrees(100, true));
    }

    @Test
    public void windInMilesPerHour() {
        assertEquals(0, Forecast.mph(0));
        assertEquals(10, Forecast.mph(16));
        assertEquals(62, Forecast.mph(100));
    }
    @Test
    public void hourlyDetailIncludesEveryHourOfOnlyTheSelectedCityDay() {
        java.time.LocalDateTime start = java.time.LocalDateTime.parse("2026-12-17T23:00");
        java.util.List<Forecast.Hour> hours = new java.util.ArrayList<>();
        for (int i = 0; i < 50; i++) hours.add(new Forecast.Hour(start.plusHours(i), 12, 0, 1, true));
        java.time.LocalDate day = start.toLocalDate().plusDays(1);
        java.util.List<Forecast.Hour> points = Forecast.onDate(hours, day);
        assertEquals(24, points.size());
        assertEquals(day.atStartOfDay(), points.get(0).time);
        assertEquals(day.atTime(23, 0), points.get(23).time);
        assertEquals(1, Forecast.onDate(hours, start.toLocalDate()).size());
        assertTrue(Forecast.onDate(hours, day.plusDays(5)).isEmpty());
    }

    @Test
    public void fridayIsFirstAndTheForecastSpansOneWeek() {
        java.time.LocalDate friday = java.time.LocalDate.parse("2026-12-18");
        java.util.List<java.time.LocalDate> week = Forecast.dates(friday, 7);
        assertEquals(friday, week.get(0));
        assertEquals(friday.plusDays(6), week.get(6));
        assertEquals(7, week.size());
    }

    @Test
    public void periodsNeverBorrowAnotherDaysReading() {
        java.time.LocalDate date = java.time.LocalDate.parse("2026-12-18");
        Forecast.Hour evening = new Forecast.Hour(date.atTime(21, 0), 16, 0, 1, false);
        java.util.List<Forecast.Hour> readings = java.util.Collections.singletonList(evening);
        assertEquals(evening, Forecast.at(readings, date, 21));
        assertEquals(null, Forecast.at(readings, date, 9));
        assertEquals(null, Forecast.at(readings, date.plusDays(1), 21));
    }

    @Test
    public void todayStartsAtFirstAvailableHourAndOtherDaysOpenAtMorning() {
        java.time.LocalDate date = java.time.LocalDate.parse("2026-12-18");
        java.util.List<Forecast.Hour> points = new java.util.ArrayList<>();
        for (int h : new int[]{3, 8, 10, 11}) {
            points.add(new Forecast.Hour(date.atTime(h, 0), 16, 0, 1, true));
        }
        assertEquals(0, Forecast.initialHourIndex(points, true));
        assertEquals(2, Forecast.initialHourIndex(points, false));
        assertTrue(Double.isNaN(points.get(0).chance));
        assertTrue(Double.isNaN(points.get(0).humidity));
    }
}
