package io.github.sumyabazar1.weather;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Open-Meteo, which needs no key: the place search, the weather now and for the next days, and the US air
 * quality index. The only thing sent is the place name typed in the search, then that place's latitude and
 * longitude. Every call blocks, so WeatherActivity makes them off the UI thread.
 */
final class Forecast {
    static final long REFRESH_MS = 30 * 60_000L;
    static final long RETRY_MS = 5 * 60_000L;
    private static final int TIMEOUT_MS = 8_000;
    /** Days including today the forecast list can show (options.xml, forecast_days). */
    static final int MIN_DAYS = 3, MAX_DAYS = 7;

    private Forecast() { }

    /** A place from the search: its name, region and country for the list, and where it is. */
    static final class Place {
        final String name;
        final String detail;
        final double latitude;
        final double longitude;

        Place(String name, String detail, double latitude, double longitude) {
            this.name = name;
            this.detail = detail;
            this.latitude = latitude;
            this.longitude = longitude;
        }
    }

    /**
     * The weather now: degrees Celsius as read (air and feels-like; {@link #degrees} rounds them for the page), the
     * WMO weather code, day or night, the relative humidity in % and the wind speed in km/h.
     */
    static final class Report {
        final double tempC;
        final double feelsC;
        /** The WMO code, rain turned into snow where the air is cold enough for it (see {@link #snowIfCold}). */
        final int code;
        final boolean day;
        final java.time.LocalDateTime now;
        final List<LocalDate> days;
        /** US AQI, or -1 when the air quality read failed. */
        final int aqi;
        final int humidity;
        final int windKmh;
        final List<Hour> hours;
        final java.util.Map<LocalDate, Day> daily;

        Report(double tempC, double feelsC, int code, boolean day, java.time.LocalDateTime now,
               int count, int aqi, int humidity, int windKmh, List<Hour> hours, java.util.Map<LocalDate, Day> daily) {
            this.tempC = tempC;
            this.feelsC = feelsC;
            this.code = code;
            this.day = day;
            this.now = now;
            this.days = dates(now.toLocalDate(), count);
            this.aqi = aqi;
            this.humidity = humidity;
            this.windKmh = windKmh;
            this.hours = hours;
            this.daily = daily;
        }
    }

    static List<LocalDate> dates(LocalDate today, int count) {
        List<LocalDate> result = new ArrayList<>();
        for (int i = 0; i < forecastDays(count); i++) result.add(today.plusDays(i));
        return result;
    }

    static Hour at(List<Hour> hours, LocalDate date, int hour) {
        java.time.LocalDateTime target = date.atTime(hour, 0);
        for (Hour point : hours) if (point.time.equals(target)) return point;
        return null;
    }

    /** Up to five places matching what was typed, best match first. Empty when nothing matches. */
    static List<Place> search(String name) throws IOException, JSONException {
        JSONObject reply = get("https://geocoding-api.open-meteo.com/v1/search?count=5&format=json&name="
                + URLEncoder.encode(name.trim(), "UTF-8") + "&language=" + Locale.getDefault().getLanguage());
        List<Place> out = new ArrayList<>();
        JSONArray results = reply.optJSONArray("results");
        if (results == null) return out;
        for (int i = 0; i < results.length(); i++) {
            JSONObject r = results.getJSONObject(i);
            StringBuilder detail = new StringBuilder(r.optString("admin1"));
            String country = r.optString("country");
            if (!country.isEmpty()) detail.append(detail.length() > 0 ? ", " : "").append(country);
            out.add(new Place(r.getString("name"), detail.toString(), r.getDouble("latitude"), r.getDouble("longitude")));
        }
        return out;
    }

    static final class Day {
        final String sunrise, sunset;
        final double daylightSeconds, precipitation, peakWind;

        Day(JSONObject daily, int index) {
            sunrise = clock(daily.optJSONArray("sunrise"), index);
            sunset = clock(daily.optJSONArray("sunset"), index);
            daylightSeconds = number(daily, "daylight_duration", index);
            precipitation = number(daily, "precipitation_sum", index);
            peakWind = number(daily, "wind_speed_10m_max", index);
        }

        private static String clock(JSONArray times, int index) {
            if (times == null || times.isNull(index)) return null;
            try {
                return java.time.LocalDateTime.parse(times.optString(index)).toLocalTime().toString();
            } catch (java.time.DateTimeException ignored) {
                return null;
            }
        }
    }

    private static double number(JSONObject data, String key, int index) {
        JSONArray values = data.optJSONArray(key);
        return values == null ? Double.NaN : values.optDouble(index);
    }

    private static java.util.Map<LocalDate, Day> daily(JSONObject reply) {
        java.util.Map<LocalDate, Day> days = new java.util.HashMap<>();
        JSONObject data = reply.optJSONObject("daily");
        JSONArray dates = data == null ? null : data.optJSONArray("time");
        if (dates != null) {
            for (int i = 0; i < dates.length(); i++) {
                try {
                    days.put(LocalDate.parse(dates.optString(i)), new Day(data, i));
                } catch (java.time.DateTimeException ignored) {
                    // Ignore a malformed date without shifting subsequent days.
                }
            }
        }
        return days;
    }

    static final class Hour {
        final java.time.LocalDateTime time;
        final double temp, precipitation, chance, feels, wind, humidity;
        final int code;
        final boolean day;

        Hour(java.time.LocalDateTime time, double temp, double precipitation, int code, boolean day) {
            this(time, temp, precipitation, code, day, Double.NaN, Double.NaN, Double.NaN, Double.NaN);
        }

        Hour(java.time.LocalDateTime time, double temp, double precipitation, int code, boolean day,
             double chance, double feels, double wind, double humidity) {
            this.chance = chance;
            this.feels = feels;
            this.wind = wind;
            this.humidity = humidity;
            this.time = time;
            this.temp = temp;
            this.precipitation = precipitation;
            this.code = code;
            this.day = day;
        }
    }

    // Both timestamps use the chosen city's clock, even when the TV is in another zone.
    private static List<Hour> hours(JSONObject reply, String current) {
        List<Hour> result = new ArrayList<>();
        JSONObject data = reply.optJSONObject("hourly");
        if (data == null) return result;
        try {
            JSONArray times = data.getJSONArray("time");
            JSONArray temps = data.getJSONArray("temperature_2m");
            JSONArray codes = data.getJSONArray("weather_code");
            JSONArray amounts = data.getJSONArray("precipitation");
            JSONArray daylight = data.getJSONArray("is_day");
            for (int i = 0; i < times.length(); i++) {
                String time = times.getString(i);
                if (time.compareTo(current) < 0 || !Double.isFinite(temps.optDouble(i))
                        || codes.isNull(i) || daylight.isNull(i)) continue;
                result.add(new Hour(java.time.LocalDateTime.parse(time), temps.optDouble(i),
                        amounts.optDouble(i), codes.getInt(i), daylight.getInt(i) == 1,
                        number(data, "precipitation_probability", i), number(data, "apparent_temperature", i),
                        number(data, "wind_speed_10m", i), number(data, "relative_humidity_2m", i)));
            }
        } catch (JSONException | java.time.DateTimeException ignored) {
            // A partial hourly feed must not hide current conditions.
        }
        return result;
    }

    static int initialHourIndex(List<Hour> points, boolean today) {
        if (!today) {
            for (int i = 0; i < points.size(); i++) {
                if (points.get(i).time.getHour() >= 9) return i;
            }
        }
        return 0;
    }

    static List<Hour> onDate(List<Hour> hours, LocalDate date) {
        List<Hour> result = new ArrayList<>();
        for (Hour hour : hours) {
            if (date.equals(hour.time.toLocalDate())) result.add(hour);
        }
        return result;
    }

    /** Days including today to show: the option, kept between {@link #MIN_DAYS} and {@link #MAX_DAYS}. */
    static int forecastDays(int wanted) {
        return Math.max(MIN_DAYS, Math.min(MAX_DAYS, wanted));
    }

    /**
     * The weather and air quality at a place, with this many days including today. The air quality is a separate
     * service: if it fails, aqi is -1.
     */
    static Report fetch(double latitude, double longitude, int days) throws IOException, JSONException {
        String where = String.format(Locale.ROOT, "latitude=%.4f&longitude=%.4f", latitude, longitude);
        // DWD's ICON model: Open-Meteo's default blend called light snow over Ulaanbaatar "overcast" while ICON,
        // and Google, had snow falling.
        JSONObject reply = get("https://api.open-meteo.com/v1/forecast?" + where + "&models=icon_seamless"
                + "&current=temperature_2m,relative_humidity_2m,apparent_temperature,weather_code,is_day,wind_speed_10m"
                + "&hourly=temperature_2m,weather_code,is_day,precipitation,precipitation_probability"
                + ",apparent_temperature,wind_speed_10m,relative_humidity_2m"
                + "&daily=sunrise,sunset,precipitation_sum,wind_speed_10m_max,daylight_duration"
                + "&timezone=auto&forecast_days=" + forecastDays(days));
        JSONObject current = reply.getJSONObject("current");
        double temp = current.getDouble("temperature_2m");
        double humidity = current.getDouble("relative_humidity_2m");
        int code = snowIfCold(current.getInt("weather_code"), temp, humidity);
        return new Report(temp, current.getDouble("apparent_temperature"),
                code, current.getInt("is_day") == 1, java.time.LocalDateTime.parse(current.getString("time")),
                days, aqiOrUnknown(where),
                (int) Math.round(humidity), (int) Math.round(current.optDouble("wind_speed_10m", 0)),
                hours(reply, current.optString("time")), daily(reply));
    }

    /**
     * The models type precipitation by the air temperature, and around freezing they call rain what reaches the
     * ground as snow (ICON and GFS: "light rain" at 1 °C in a Ulaanbaatar blizzard). The wet-bulb temperature,
     * which counts how dry the air is, decides better: at 1 °C or below, rain and drizzle become snow of the same
     * strength. Freezing rain and drizzle stay, as they are what falls.
     */
    static int snowIfCold(int code, double tempC, double humidity) {
        if (wetBulb(tempC, humidity) > 1.0) return code;
        switch (code) {
            case 51: case 53: case 61: case 80: return 71;
            case 55: case 63: case 81: return 73;
            case 65: case 82: return 75;
            default: return code;
        }
    }

    /** Stull (2011), from the air temperature in °C and the relative humidity in %; within 1 °C at sea level. */
    static double wetBulb(double t, double rh) {
        return t * Math.atan(0.151977 * Math.sqrt(rh + 8.313659)) + Math.atan(t + rh) - Math.atan(rh - 1.676331)
                + 0.00391838 * Math.pow(rh, 1.5) * Math.atan(0.023101 * rh) - 4.686035;
    }

    private static int aqiOrUnknown(String where) {
        try {
            JSONObject current = get("https://air-quality-api.open-meteo.com/v1/air-quality?" + where
                    + "&current=us_aqi").getJSONObject("current");
            return current.isNull("us_aqi") ? -1 : current.getInt("us_aqi");
        } catch (IOException | JSONException e) {
            return -1;
        }
    }

    private static JSONObject get(String url) throws IOException, JSONException {
        HttpURLConnection connection = (HttpURLConnection) new URL(url).openConnection();
        connection.setConnectTimeout(TIMEOUT_MS);
        connection.setReadTimeout(TIMEOUT_MS);
        try (InputStream in = connection.getInputStream()) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buffer = new byte[4096];
            for (int n; (n = in.read(buffer)) != -1; ) out.write(buffer, 0, n);
            return new JSONObject(new String(out.toByteArray(), StandardCharsets.UTF_8));
        } finally {
            connection.disconnect();
        }
    }

    /** Whole degrees for the page: Celsius as read, or Fahrenheit converted before rounding (options.xml temperature_unit). */
    static int degrees(double celsius, boolean fahrenheit) {
        return (int) Math.round(fahrenheit ? celsius * 9 / 5 + 32 : celsius);
    }

    /** Whole miles per hour from km/h. */
    static int mph(int kmh) {
        return (int) Math.round(kmh / 1.609344);
    }

    // ---- words and colours -------------------------------------------------------------------------

    /** The words for a WMO weather code, as fine as the code goes ("Light snow", not "Snow"). */
    static int sky(int code, boolean day) {
        switch (code) {
            case 0: return day ? R.string.sky_sunny : R.string.sky_clear;
            case 1: return day ? R.string.sky_mostly_sunny : R.string.sky_mostly_clear;
            case 2: return R.string.sky_partly_cloudy;
            case 3: return R.string.sky_cloudy;
            case 45: case 48: return R.string.sky_fog;
            case 51: case 53: case 55: return R.string.sky_drizzle;
            case 56: case 57: return R.string.sky_freezing_drizzle;
            case 61: return R.string.sky_light_rain;
            case 63: return R.string.sky_rain;
            case 65: return R.string.sky_heavy_rain;
            case 66: case 67: return R.string.sky_freezing_rain;
            case 71: return R.string.sky_light_snow;
            case 73: return R.string.sky_snow;
            case 75: return R.string.sky_heavy_snow;
            case 77: return R.string.sky_snow_grains;
            case 80: case 81: case 82: return R.string.sky_showers;
            case 85: case 86: return R.string.sky_snow_showers;
            default: return code >= 95 ? R.string.sky_thunderstorm : R.string.sky_cloudy;
        }
    }

    /** US AQI bands: upper bound, words, pill colour. */
    private static final int[] AQI_MAX = {50, 100, 150, 200, 300, Integer.MAX_VALUE};
    private static final int[] AQI_LABEL = {R.string.aqi_good, R.string.aqi_moderate, R.string.aqi_sensitive,
            R.string.aqi_unhealthy, R.string.aqi_very_unhealthy, R.string.aqi_hazardous};
    private static final int[] AQI_COLOUR = {0xE643A047, 0xE6FBC02D, 0xE6FB8C00, 0xE6E53935, 0xE68E24AA, 0xE67E0023};

    static int aqiBand(int aqi) {
        int band = 0;
        while (aqi > AQI_MAX[band]) band++;
        return band;
    }

    static int aqiLabel(int aqi) {
        return AQI_LABEL[aqiBand(aqi)];
    }

    static int aqiColour(int aqi) {
        return AQI_COLOUR[aqiBand(aqi)];
    }

    /** Dark text on the yellow band, white on the others. */
    static int aqiTextColour(int aqi) {
        return aqiBand(aqi) == 1 ? 0xFF1A1A1A : 0xFFFFFFFF;
    }
}
