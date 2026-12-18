package io.github.sumyabazar1.weather;

import android.app.Activity;
import android.app.Dialog;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Shader;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;

/** The overview stays in place under this screen, so Back restores the original row. */
final class DayForecastDialog extends Dialog {
    private static final int WHITE = 0xfff4f9ff, MUTED = 0xffb7cee3;
    private static final int BLUE = 0xff82ddff, GOLD = 0xffffce83;
    private static final String UNKNOWN = "N/A";
    private final Forecast.Report report;
    private final boolean fahrenheit;
    private final String city;
    private int index;

    DayForecastDialog(Activity activity, Forecast.Report report, LocalDate date, String city, boolean fahrenheit) {
        super(activity, android.R.style.Theme_Material_NoActionBar_Fullscreen);
        this.report = report;
        this.fahrenheit = fahrenheit;
        this.city = city;
        index = report.days.indexOf(date);
    }

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        render();
    }

    @Override public boolean dispatchKeyEvent(KeyEvent event) {
        int key = event.getKeyCode();
        if (key == KeyEvent.KEYCODE_DPAD_LEFT || key == KeyEvent.KEYCODE_DPAD_RIGHT) {
            int next = index + (key == KeyEvent.KEYCODE_DPAD_LEFT ? -1 : 1);
            if (event.getAction() == KeyEvent.ACTION_DOWN && event.getRepeatCount() == 0
                    && next >= 0 && next < report.days.size()) {
                index = next;
                render();
            }
            return true;
        }
        return super.dispatchKeyEvent(event);
    }

    private void render() {
        LocalDate date = report.days.get(index);
        Forecast.Day day = report.daily.get(date);
        List<Forecast.Hour> points = Forecast.onDate(report.hours, date);
        LinearLayout root = column();
        root.setBackground(new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{0xff183c5b, 0xff0a2139, 0xff061525}));
        root.setPadding(dp(32), dp(22), dp(32), dp(20));
        LinearLayout title = row();
        String selected = date.format(DateTimeFormatter.ofPattern("EEEE, d MMMM"));
        TextView dateTitle = text((index > 0 ? "‹   " : "") + selected
                + (index + 1 < report.days.size() ? "   ›" : ""), 26, WHITE);
        dateTitle.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        title.addView(dateTitle, weight(2));
        TextView location = text(city, 20, BLUE);
        location.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        location.setSingleLine();
        location.setEllipsize(android.text.TextUtils.TruncateAt.END);
        title.addView(location, weight(1));
        root.addView(title, -1, dp(44));
        LinearLayout body = row();
        body.setPadding(0, dp(14), 0, dp(12));
        root.addView(body, new LinearLayout.LayoutParams(-1, 0, 1));
        LinearLayout overview = column();
        overview.setBackground(panel(0x70051829));
        overview.setPadding(dp(16), dp(14), dp(16), dp(14));
        body.addView(overview, dp(245), -1);
        overview.addView(text(str(R.string.daylight), 16, MUTED), -1, -2);
        String duration = UNKNOWN;
        if (day != null && Double.isFinite(day.daylightSeconds)) {
            long minutes = Math.round(day.daylightSeconds / 60);
            duration = String.format(Locale.getDefault(), "%d h %02d min", minutes / 60, minutes % 60);
        }
        overview.addView(text(duration, 25, GOLD), -1, -2);
        if (day != null && day.sunrise != null && day.sunset != null) {
            overview.addView(new DaylightArc(), -1, dp(58));
        }
        pair(overview, str(R.string.sunrise), str(R.string.sunset), MUTED, 14);
        pair(overview, day == null || day.sunrise == null ? UNKNOWN : day.sunrise,
                day == null || day.sunset == null ? UNKNOWN : day.sunset, WHITE, 21);
        metric(overview, R.string.total_precip, day == null ? UNKNOWN : amount(day.precipitation), BLUE);
        metric(overview, R.string.peak_wind, day == null ? UNKNOWN : speed(day.peakWind), WHITE);

        LinearLayout hourly = column();
        hourly.setPadding(dp(18), 0, 0, 0);
        body.addView(hourly, new LinearLayout.LayoutParams(0, -1, 1));
        LinearLayout headings = dataRow();
        int[] labels = {R.string.time_column, R.string.conditions_column, R.string.temp_column,
                R.string.feels_column, R.string.chance_column, R.string.precip_column,
                R.string.wind_column, R.string.humidity_column};
        for (int label : labels) cell(headings, text(str(label), 13, MUTED));
        hourly.addView(headings, -1, dp(48));
        ScrollView scroll = new ScrollView(getContext());
        scroll.setFocusable(false);
        scroll.setVerticalScrollBarEnabled(true);
        LinearLayout rows = column();
        scroll.addView(rows);
        hourly.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        if (points.isEmpty()) rows.addView(text(str(R.string.no_hours), 16, MUTED), -1, dp(80));
        for (Forecast.Hour point : points) {
            LinearLayout line = dataRow();
            int base = rows.getChildCount() % 2 == 0 ? 0x121fc4ff : 0x00000000;
            line.setFocusable(true);
            line.setBackground(panel(base));
            line.setOnFocusChangeListener((v, focused) -> v.setBackground(panel(focused ? 0xff22638a : base)));
            cell(line, text(point.time.toLocalTime().toString(), 15, WHITE));
            LinearLayout condition = row();
            ImageView icon = new ImageView(getContext());
            icon.setImageDrawable(new WeatherSymbol(point.code, point.day));
            condition.addView(icon, dp(28), dp(28));
            TextView sky = text(str(Forecast.sky(point.code, point.day)), 14, WHITE);
            sky.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
            sky.setPadding(dp(4), 0, 0, 0);
            condition.addView(sky, weight(1));
            cell(line, condition);
            cell(line, text(degrees(point.temp), 18, WHITE));
            cell(line, text(degrees(point.feels), 16, MUTED));
            cell(line, text(percent(point.chance), 15, point.chance >= 40 ? BLUE : WHITE));
            cell(line, text(amount(point.precipitation), 14, point.precipitation > 0 ? BLUE : MUTED));
            cell(line, text(speed(point.wind), 13, WHITE));
            cell(line, text(percent(point.humidity), 14, MUTED));
            line.setMinimumHeight(dp(48));
            rows.addView(line, -1, -2);
        }
        root.addView(text(str(R.string.day_controls), 14, MUTED), -1, dp(28));
        setContentView(root);
        if (!points.isEmpty()) {
            int start = Forecast.initialHourIndex(points, index == 0);
            View target = rows.getChildAt(start);
            target.requestFocus();
            scroll.post(() -> scroll.scrollTo(0, Math.max(0, target.getTop() - dp(96))));
        }
    }

    private String str(int id) { return getContext().getString(id); }

    private String degrees(double value) {
        return Double.isFinite(value) ? Forecast.degrees(value, fahrenheit) + "°" : UNKNOWN;
    }

    private String speed(double value) {
        if (!Double.isFinite(value)) return UNKNOWN;
        return fahrenheit ? Math.round(value / 1.609344) + " mph" : Math.round(value) + " km/h";
    }

    private String percent(double value) {
        return Double.isFinite(value) ? Math.round(value) + "%" : UNKNOWN;
    }

    private String amount(double value) {
        return Double.isFinite(value) ? getContext().getString(R.string.precipitation_mm, value) : UNKNOWN;
    }

    private void metric(LinearLayout parent, int name, String value, int colour) {
        LinearLayout block = column();
        block.setGravity(Gravity.CENTER);
        block.addView(text(str(name), 15, MUTED));
        block.addView(text(value, 23, colour));
        parent.addView(block, new LinearLayout.LayoutParams(-1, 0, 1));
    }

    private void pair(LinearLayout parent, String left, String right, int colour, int size) {
        LinearLayout line = row();
        line.addView(text(left, size, colour), weight(1));
        line.addView(text(right, size, colour), weight(1));
        parent.addView(line, -1, -2);
    }

    private LinearLayout dataRow() {
        LinearLayout line = row();
        line.setPadding(dp(3), dp(2), dp(3), dp(2));
        return line;
    }

    private static final float[] WIDTHS = {56, 144, 54, 65, 75, 73, 82, 70};

    private void cell(LinearLayout line, View view) {
        line.addView(view, weight(WIDTHS[line.getChildCount()]));
    }

    private LinearLayout.LayoutParams weight(float fraction) {
        return new LinearLayout.LayoutParams(0, -2, fraction);
    }

    private int dp(int value) {
        return Math.round(value * getContext().getResources().getDisplayMetrics().density);
    }

    private GradientDrawable panel(int colour) {
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(colour);
        shape.setCornerRadius(dp(10));
        return shape;
    }

    private LinearLayout row() {
        LinearLayout line = new LinearLayout(getContext());
        line.setGravity(Gravity.CENTER_VERTICAL);
        line.setBaselineAligned(false);
        return line;
    }

    private LinearLayout column() {
        LinearLayout layout = new LinearLayout(getContext());
        layout.setOrientation(LinearLayout.VERTICAL);
        return layout;
    }

    private TextView text(String value, int size, int colour) {
        TextView view = new TextView(getContext());
        view.setText(value);
        view.setTextColor(colour);
        view.setGravity(Gravity.CENTER);
        view.setTextSize(size);
        view.setFontFeatureSettings("tnum");
        return view;
    }

    private final class DaylightArc extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path arc = new Path();

        DaylightArc() { super(DayForecastDialog.this.getContext()); }

        @Override protected void onSizeChanged(int w, int h, int oldW, int oldH) {
            arc.reset();
            arc.moveTo(w * .25f, h * .88f);
            arc.quadTo(w * .5f, -h * .38f, w * .75f, h * .88f);
            paint.setShader(new LinearGradient(0, 0, 0, h, GOLD, 0x00ffbd61, Shader.TileMode.CLAMP));
        }

        @Override protected void onDraw(Canvas canvas) {
            float w = getWidth(), h = getHeight();
            paint.setStyle(Paint.Style.FILL);
            canvas.drawPath(arc, paint);
            Shader glow = paint.getShader();
            paint.setShader(null);
            paint.setColor(GOLD);
            paint.setStrokeWidth(dp(2));
            paint.setStyle(Paint.Style.STROKE);
            canvas.drawPath(arc, paint);
            paint.setStyle(Paint.Style.FILL);
            canvas.drawCircle(w * .5f, h * .25f, dp(8), paint);
            canvas.drawCircle(w * .25f, h * .88f, dp(3), paint);
            canvas.drawCircle(w * .75f, h * .88f, dp(3), paint);
            paint.setShader(glow);
        }
    }
}
