package io.github.sumyabazar1.weather;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.SharedPreferences;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.text.format.DateFormat;
import android.view.Gravity;
import android.widget.ImageView;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.time.format.TextStyle;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * The weather for one place, full screen: now, the air quality and the next days (options.xml). It reads Open-Meteo only
 * while it is on screen (every {@link Forecast#REFRESH_MS}, or {@link Forecast#RETRY_MS} after a failure) and
 * does nothing in the background. The place is chosen once with a search and kept in the app's preferences.
 */
public final class WeatherActivity extends Activity {
    private static final String PREFS = "place";

    private final ExecutorService io = Executors.newSingleThreadExecutor();
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Runnable tick = this::refresh;
    private SharedPreferences place;
    private SharedPreferences options;
    private View root;
    private View content;
    private TextView message;
    private TextView citySearchStatus;
    private boolean shown;
    private boolean resumed;
    private int requestId;
    private final CitySearch citySearch = new CitySearch();
    private Forecast.Report lastReport;
    private Date updatedAt;
    private boolean refreshFailed;
    /** Saved choices, falling back to options.xml until the owner changes them. */
    private int forecastDays;
    private boolean showHumidity;
    private boolean showWind;
    /** Degrees Fahrenheit (and mph), and the other unit on the "Feels like" line. */
    private boolean fahrenheit;
    private boolean bothUnits;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        setContentView(R.layout.activity_weather);
        place = getSharedPreferences(PREFS, MODE_PRIVATE);
        options = getSharedPreferences("options", MODE_PRIVATE);
        readOptions();
        root = findViewById(R.id.root);
        content = findViewById(R.id.content);
        message = findViewById(R.id.message);
        View changeCity = findViewById(R.id.changeCity);
        changeCity.setOnClickListener(v -> pickCity());
        findViewById(R.id.weatherSettings).setOnClickListener(v -> settings());
        changeCity.requestFocus();
        if (!place.contains("name")) {
            message.setText(R.string.pick_first);
            pickCity();
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        resumed = true;
        if (place.contains("name")) refresh();
    }

    @Override
    protected void onPause() {
        super.onPause();
        resumed = false;
        requestId++;
        citySearch.cancel();
        if (citySearchStatus != null) citySearchStatus.setVisibility(View.GONE);
        main.removeCallbacks(tick);   // nothing runs while the page is not on screen
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        io.shutdownNow();
    }

    private void refresh() {
        main.removeCallbacks(tick);
        if (!resumed || !place.contains("name")) return;
        int request = ++requestId;
        int requestedDays = forecastDays;
        double lat = Double.longBitsToDouble(place.getLong("lat", 0));
        double lon = Double.longBitsToDouble(place.getLong("lon", 0));
        io.execute(() -> {
            Forecast.Report report;
            try {
                report = Forecast.fetch(lat, lon, requestedDays);
            } catch (Exception e) {
                report = null;
            }
            Forecast.Report result = report;
            main.post(() -> {
                if (isDestroyed() || !resumed || request != requestId) return;
                refreshFailed = result == null;
                if (result != null) {
                    lastReport = result;
                    updatedAt = new Date();
                    show(result);
                } else if (shown) {
                    showUpdateStatus();
                } else {
                    message.setText(R.string.offline);
                }
                main.postDelayed(tick, result != null ? Forecast.REFRESH_MS : Forecast.RETRY_MS);
            });
        });
    }

    private void show(Forecast.Report r) {
        shown = true;
        root.setBackground(Forecast.backdrop(r.code, r.day));
        ((TextView) findViewById(R.id.place)).setText(place.getString("name", ""));
        ((TextView) findViewById(R.id.temp)).setText(Forecast.degrees(r.tempC, fahrenheit) + "°");
        ((TextView) findViewById(R.id.sky)).setText(Forecast.sky(r.code, r.day));
        ((android.widget.ImageView) findViewById(R.id.currentSymbol)).setImageDrawable(
                new WeatherSymbol(r.code, r.day));
        StringBuilder feels = new StringBuilder();
        if (bothUnits) {
            feels.append(getString(fahrenheit ? R.string.other_unit_c : R.string.other_unit_f,
                    Forecast.degrees(r.tempC, !fahrenheit))).append(" · ");
        }
        feels.append(getString(R.string.feels_like, Forecast.degrees(r.feelsC, fahrenheit)));
        if (showHumidity) feels.append(" · ").append(getString(R.string.humidity, r.humidity));
        if (showWind) {
            feels.append(" · ").append(fahrenheit ? getString(R.string.wind_mph, Forecast.mph(r.windKmh))
                    : getString(R.string.wind, r.windKmh));
        }
        ((TextView) findViewById(R.id.feels)).setText(feels);
        TextView todayRange = findViewById(R.id.todayRange);
        boolean hasTodayRange = Double.isFinite(r.todayHighC) && Double.isFinite(r.todayLowC);
        todayRange.setVisibility(hasTodayRange ? View.VISIBLE : View.GONE);
        if (hasTodayRange) {
            todayRange.setText(getString(R.string.forecast_today_range, Forecast.degrees(r.todayHighC, fahrenheit),
                    Forecast.degrees(r.todayLowC, fahrenheit)));
        }

        TextView air = findViewById(R.id.airQuality);
        if (r.aqi >= 0) {
            air.setText(getString(R.string.aqi_line, r.aqi, getString(Forecast.aqiLabel(r.aqi))));
            air.setTextColor(Forecast.aqiTextColour(r.aqi));
            GradientDrawable pill = new GradientDrawable();
            pill.setColor(Forecast.aqiColour(r.aqi));
            pill.setCornerRadius(100 * getResources().getDisplayMetrics().density);
            air.setBackground(pill);
            air.setVisibility(View.VISIBLE);
        } else {
            air.setVisibility(View.GONE);
        }

        LinearLayout days = findViewById(R.id.days);
        View prior = days.getFocusedChild();
        Object selected = prior == null ? null : prior.getTag();
        days.removeAllViews();
        int count = Math.min(forecastDays, r.days.size());
        TextView period = findViewById(R.id.period);
        period.setText(R.string.daily_outlook);
        showHours(r, null);
        double min = Double.POSITIVE_INFINITY, max = Double.NEGATIVE_INFINITY;
        for (Forecast.Day day : r.days.subList(0, count)) {
            min = Math.min(min, day.minC);
            max = Math.max(max, day.maxC);
        }
        for (Forecast.Day d : r.days.subList(0, count)) {
            View row = getLayoutInflater().inflate(R.layout.item_day, days, false);
            row.setTag(d.date);
            String name = d.date.getDayOfWeek().getDisplayName(TextStyle.FULL, Locale.getDefault());
            String sky = getString(Forecast.sky(d.code, true));
            ((TextView) row.findViewById(R.id.dayName)).setText(name);
            ((ImageView) row.findViewById(R.id.daySymbol)).setImageDrawable(new WeatherSymbol(d.code, true));
            int high = Forecast.degrees(d.maxC, fahrenheit), low = Forecast.degrees(d.minC, fahrenheit);
            ((TextView) row.findViewById(R.id.dayHigh)).setText(high + "°");
            ((TextView) row.findViewById(R.id.dayLow)).setText(low + "°");
            ((TemperatureRange) row.findViewById(R.id.range)).bind(d, min, max);
            row.setContentDescription(name + ", " + sky + ", " + getString(R.string.forecast_today_range, high, low));
            row.setOnFocusChangeListener((v, focused) -> {
                v.setBackgroundColor(focused ? 0x443fabff : 0);
                if (focused && lastReport == r) showHours(r, d.date);
                else if (lastReport == r) showHours(r, null);
            });
            row.setOnClickListener(v -> {
                LinearLayout list = new LinearLayout(this);
                list.setPadding(dp(18), dp(12), dp(18), dp(20));
                fillHours(list, Forecast.outlook(r.hours, d.date));
                new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                        .setTitle(name + " · " + sky + " · " + getString(R.string.forecast_today_range, high, low))
                        .setView(list).setPositiveButton(android.R.string.ok, null).show();
            });
            days.addView(row);
            if (d.date.equals(selected)) row.requestFocus();
        }

        showUpdateStatus();
        message.setVisibility(View.GONE);
        content.setVisibility(View.VISIBLE);
    }

    private int dp(int size) {
        return Math.round(size * getResources().getDisplayMetrics().density);
    }

    private void showHours(Forecast.Report report, LocalDate date) {
        TextView title = findViewById(R.id.outlook);
        String caption = getString(R.string.next_hours);
        for (Forecast.Day day : report.days) {
            if (day.date.equals(date)) {
                caption = date.format(DateTimeFormatter.ofPattern("EEE d MMM")) + " · "
                        + getString(Forecast.sky(day.code, true));
                break;
            }
        }
        title.setText(caption);
        fillHours(findViewById(R.id.hours), Forecast.outlook(report.hours, date));
    }

    private void fillHours(LinearLayout list, List<Forecast.Hour> hours) {
        list.removeAllViews();
        if (hours.isEmpty()) {
            reading(list, getString(R.string.no_hours), 15, 0xffc5e4ff);
            return;
        }
        for (Forecast.Hour hour : hours) {
            LinearLayout cell = new LinearLayout(this);
            cell.setOrientation(LinearLayout.VERTICAL);
            cell.setMinimumWidth(dp(68));
            cell.setGravity(Gravity.CENTER_HORIZONTAL);
            reading(cell, hour.time.toLocalTime().toString(), 14, 0xffcee6fc);
            ImageView icon = new ImageView(this);
            icon.setImageDrawable(new WeatherSymbol(hour.code, hour.day));
            icon.setContentDescription(getString(Forecast.sky(hour.code, hour.day)));
            cell.addView(icon, dp(36), dp(36));
            reading(cell, Forecast.degrees(hour.temp, fahrenheit) + "°", 19, 0xffffffff);
            if (hour.precipitation > 0) {
                reading(cell, getString(R.string.precipitation_mm, hour.precipitation), 13, 0xff8cddff);
            }
            list.addView(cell, new LinearLayout.LayoutParams(0, -2, 1));
        }
    }

    private void reading(LinearLayout parent, String value, int size, int colour) {
        TextView text = new TextView(this);
        text.setText(value);
        text.setTextColor(colour);
        text.setTextSize(size);
        parent.addView(text);
    }

    private void showUpdateStatus() {
        TextView status = findViewById(R.id.updated);
        status.setVisibility(updatedAt == null ? View.GONE : View.VISIBLE);
        if (updatedAt != null) {
            status.setText(getString(refreshFailed ? R.string.updated_stale : R.string.updated,
                    DateFormat.getTimeFormat(this).format(updatedAt)));
        }
    }

    private void readOptions() {
        forecastDays = Forecast.forecastDays(options.getInt("forecast_days",
                getResources().getInteger(R.integer.forecast_days)));
        showHumidity = options.getBoolean("show_humidity", getResources().getBoolean(R.bool.show_humidity));
        showWind = options.getBoolean("show_wind", getResources().getBoolean(R.bool.show_wind));
        fahrenheit = options.getBoolean("fahrenheit", "f".equalsIgnoreCase(getString(R.string.temperature_unit).trim()));
        bothUnits = options.getBoolean("show_both_units", getResources().getBoolean(R.bool.show_both_units));
    }

    private String optionRow(int label, boolean enabled) {
        return getString(R.string.setting_value, getString(label), getString(enabled ? R.string.option_on : R.string.option_off));
    }

    private String[] optionRows() {
        return new String[] {
                getString(R.string.setting_value, getString(R.string.setting_units),
                        getString(fahrenheit ? R.string.unit_f : R.string.unit_c)),
                optionRow(R.string.setting_both_units, bothUnits),
                getString(R.string.setting_value, getString(R.string.setting_days),
                        dayCount(forecastDays)),
                optionRow(R.string.setting_humidity, showHumidity),
                optionRow(R.string.setting_wind, showWind),
                getString(R.string.setting_reset)
        };
    }

    private String dayCount(int days) {
        return getResources().getQuantityString(R.plurals.day_count, days, days);
    }

    /** Native lists keep D-pad focus, checked values and Back handling without a new dependency. */
    private void settings() {
        int initialDays = forecastDays;
        // The array overload uses a fixed-size list; saved changes must be able to replace its rows.
        ArrayAdapter<String> rows = new ArrayAdapter<>(this, android.R.layout.simple_list_item_1, new ArrayList<>());
        rows.addAll(optionRows());
        AlertDialog dialog = new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle(R.string.weather_settings)
                .setAdapter(rows, null)
                .setNegativeButton(R.string.settings_done, null)
                .create();
        Runnable changed = () -> {
            readOptions();
            rows.setNotifyOnChange(false);
            rows.clear();
            rows.addAll(optionRows());
            rows.notifyDataSetChanged();
            if (lastReport != null) show(lastReport); // Display choices do not make another network request.
        };
        dialog.setOnDismissListener(d -> {
            if (forecastDays != initialDays) refresh(); // One fetch after all choices, including Back.
        });
        dialog.show();
        dialog.getListView().setOnItemClickListener((parent, view, position, id) -> {
            if (position == 0) {
                new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                        .setTitle(R.string.setting_units)
                        .setSingleChoiceItems(new String[] {getString(R.string.unit_c), getString(R.string.unit_f)},
                                fahrenheit ? 1 : 0, (picker, which) -> {
                                    options.edit().putBoolean("fahrenheit", which == 1).apply();
                                    changed.run();
                                    picker.dismiss();
                                })
                        .setNegativeButton(android.R.string.cancel, null).show();
            } else if (position == 2) {
                String[] days = new String[Forecast.MAX_DAYS - Forecast.MIN_DAYS + 1];
                for (int i = 0; i < days.length; i++) days[i] = dayCount(i + Forecast.MIN_DAYS);
                new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                        .setTitle(R.string.setting_days)
                        .setSingleChoiceItems(days, forecastDays - Forecast.MIN_DAYS, (picker, which) -> {
                            options.edit().putInt("forecast_days", which + Forecast.MIN_DAYS).apply();
                            changed.run();
                            picker.dismiss();
                        })
                        .setNegativeButton(android.R.string.cancel, null).show();
            } else {
                if (position == 1) options.edit().putBoolean("show_both_units", !bothUnits).apply();
                if (position == 3) options.edit().putBoolean("show_humidity", !showHumidity).apply();
                if (position == 4) options.edit().putBoolean("show_wind", !showWind).apply();
                if (position == 5) options.edit().clear().apply(); // Never clears the chosen city.
                changed.run();
            }
        });
        dialog.getListView().requestFocus();
        dialog.getListView().setSelection(0);
    }

    /** Type a city, pick it from the matches, keep it. Back leaves the current place as it was. */
    private void pickCity() {
        pickCity("");
    }

    private void pickCity(String draft) {
        EditText name = new EditText(this);
        name.setSingleLine(true);
        name.setHint(R.string.pick_hint);
        name.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        name.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        name.setText(draft);
        name.setSelection(name.length());
        int pad = Math.round(24 * getResources().getDisplayMetrics().density);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(pad, pad / 2, pad, 0);
        box.addView(name, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT));
        TextView status = new TextView(this);
        status.setTextSize(17);
        status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        status.setVisibility(View.GONE);
        box.addView(status);
        AlertDialog dialog = new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle(R.string.pick_title)
                .setView(box)
                .setPositiveButton(R.string.pick_search, null)
                .create();
        Runnable submit = () -> searchCity(dialog, name, status);
        name.setOnEditorActionListener((view, action, event) -> {
            boolean enter = event != null && event.getKeyCode() == android.view.KeyEvent.KEYCODE_ENTER
                    && event.getAction() == android.view.KeyEvent.ACTION_DOWN;
            if (action != EditorInfo.IME_ACTION_SEARCH && !enter) return false;
            submit.run();
            return true;
        });
        citySearchStatus = status;
        dialog.setOnDismissListener(ignored -> {
            if (citySearchStatus == status) {
                citySearch.cancel();
                citySearchStatus = null;
            }
        });
        dialog.show();
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> submit.run());
        name.requestFocus();
    }

    private void searchCity(AlertDialog dialog, EditText name, TextView status) {
        if (!resumed || !dialog.isShowing()) return;
        String query = name.getText().toString().trim();
        status.setVisibility(View.VISIBLE);
        if (query.isEmpty()) {
            citySearch.cancel();
            status.setText(R.string.pick_first);
            name.requestFocus();
            return;
        }
        int attempt = citySearch.start(query);
        if (attempt == CitySearch.DUPLICATE) return;
        status.setText(R.string.searching_city);
        io.execute(() -> {
            List<Forecast.Place> found;
            try {
                found = Forecast.search(query);
            } catch (Exception e) {
                found = null;
            }
            List<Forecast.Place> places = found;
            main.post(() -> {
                if (isDestroyed() || !resumed || !dialog.isShowing() || !citySearch.complete(attempt)) return;
                if (!query.equals(name.getText().toString().trim())) {
                    status.setVisibility(View.GONE);
                } else if (places == null) {
                    status.setText(R.string.search_city_unavailable);
                } else if (places.isEmpty()) {
                    status.setText(getString(R.string.pick_none, query));
                    name.requestFocus();
                } else {
                    dialog.dismiss();
                    choose(places, query);
                }
            });
        });
    }

    private void choose(List<Forecast.Place> places, String query) {
        CharSequence[] rows = new CharSequence[places.size()];
        for (int i = 0; i < rows.length; i++) {
            Forecast.Place p = places.get(i);
            rows[i] = p.detail.isEmpty() ? p.name : p.name + " · " + p.detail;
        }
        new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle(R.string.pick_title)
                .setItems(rows, (d, which) -> {
                    Forecast.Place p = places.get(which);
                    place.edit()
                            .putString("name", p.name)
                            .putLong("lat", Double.doubleToRawLongBits(p.latitude))
                            .putLong("lon", Double.doubleToRawLongBits(p.longitude))
                            .apply();
                    lastReport = null;
                    updatedAt = null;
                    refreshFailed = false;
                    showUpdateStatus();
                    shown = false;
                    content.setVisibility(View.INVISIBLE);
                    message.setVisibility(View.VISIBLE);
                    message.setText(R.string.loading);
                    refresh();
                })
                .setNegativeButton(R.string.change_city, (dialog, which) -> pickCity(query))
                .setOnCancelListener(dialog -> pickCity(query))
                .show();
    }
}
