package com.gathin.tvhome;

import android.app.Activity;
import android.content.Intent;
import android.content.ActivityNotFoundException;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.media.tv.TvContract;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.gathin.tvhome.StremioMovieSource.FocusAnchor;
import com.gathin.tvhome.StremioMovieSource.Movie;
import com.gathin.tvhome.StremioMovieSource.ViewState;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Optional, theme-enabled Stremio shelf. The TV provider supplies the titles and launch intents;
 * the launcher never reads a Stremio account or invents viewing history.
 */
final class ContentRows {
    static final int PERMISSION_REQUEST = 409;
    private static final String PILOT_PACKAGE = "com.gathin.tvhome.birzpilot";
    private static final String TV_LISTINGS_PERMISSION = "android.permission.READ_TV_LISTINGS";
    private static final String STREMIO = StremioMovieSource.PACKAGE;
    private static final int MAX_ITEMS = 24;
    private final Activity activity;
    private final LinearLayout panel;
    private final LinearLayout tabs;
    private final HorizontalScrollView scroller;
    private final LinearLayout cards;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final ExecutorService artworkWorker = Executors.newFixedThreadPool(2);
    private final android.util.LruCache<String, Bitmap> artworkCache = new android.util.LruCache<String, Bitmap>(3 * 1024 * 1024) {
        @Override protected int sizeOf(String key, Bitmap value) { return value.getAllocationByteCount(); }
    };
    private final Map<String, List<Movie>> categories = new LinkedHashMap<>();
    private final Map<String, FocusAnchor> rememberedMovies = new LinkedHashMap<>();
    private int generation;
    private volatile int posterGeneration;
    private ViewState viewState;
    private volatile boolean closed;
    private String selectedCategory;

    private ContentRows(Activity activity, LinearLayout panel, LinearLayout tabs,
                        HorizontalScrollView scroller, LinearLayout cards) {
        this.activity = activity;
        this.panel = panel;
        this.tabs = tabs;
        this.scroller = scroller;
        this.cards = cards;
    }

    static ContentRows attach(Activity activity, View grid) {
        if (!PILOT_PACKAGE.equals(activity.getPackageName()) || !enabled(activity)) return null;
        if (!(grid.getParent() instanceof ViewGroup)) return null;
        ViewGroup wrapper = (ViewGroup) grid.getParent();
        if (!(wrapper.getParent() instanceof LinearLayout)) return null;
        LinearLayout column = (LinearLayout) wrapper.getParent();
        LinearLayout panel = new LinearLayout(activity);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(dp(activity, 16), dp(activity, 12), dp(activity, 16), dp(activity, 10));
        panel.setVisibility(View.GONE);
        TextView heading = new TextView(activity);
        heading.setText(R.string.stremio_shelf_title);
        heading.setTextColor(Color.WHITE);
        heading.setTextSize(20);
        heading.setTypeface(null, android.graphics.Typeface.BOLD);
        panel.addView(heading, new LinearLayout.LayoutParams(-1, dp(activity, 32)));
        LinearLayout tabs = new LinearLayout(activity);
        tabs.setOrientation(LinearLayout.HORIZONTAL);
        HorizontalScrollView tabStrip = new HorizontalScrollView(activity);
        tabStrip.setHorizontalScrollBarEnabled(false);
        tabStrip.addView(tabs);
        panel.addView(tabStrip, new LinearLayout.LayoutParams(-1, dp(activity, 48)));
        HorizontalScrollView scroller = new HorizontalScrollView(activity);
        scroller.setHorizontalScrollBarEnabled(false);
        scroller.setClipToPadding(false);
        LinearLayout cards = new LinearLayout(activity);
        cards.setOrientation(LinearLayout.HORIZONTAL);
        cards.setGravity(Gravity.CENTER_VERTICAL);
        scroller.addView(cards);
        panel.addView(scroller, new LinearLayout.LayoutParams(-1, dp(activity, 159)));
        column.addView(panel, column.indexOfChild(wrapper) + 1,
                new LinearLayout.LayoutParams(-1, -2));
        return new ContentRows(activity, panel, tabs, scroller, cards);
    }

    private static boolean enabled(Activity activity) {
        File dir = activity.getExternalFilesDir(null);
        if (dir == null) return false;
        File file = new File(dir, Config.FILE_NAME);
        if (!file.isFile() || file.length() > 128 * 1024) return false;
        try (InputStream in = new FileInputStream(file)) {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            byte[] chunk = new byte[2048];
            int count;
            while ((count = in.read(chunk)) != -1) bytes.write(chunk, 0, count);
            return new JSONObject(bytes.toString("UTF-8")).optBoolean("content_rows", false);
        } catch (Exception ignored) {
            return false;
        }
    }

    boolean focusEntry() {
        if (panel.getVisibility() != View.VISIBLE) return false;
        View first = null;
        for (int i = 0; i < tabs.getChildCount(); i++) {
            View tab = tabs.getChildAt(i);
            if (!tab.isFocusable()) continue;
            if (tab.isSelected()) return tab.requestFocus();
            if (first == null) first = tab;
        }
        return first != null && first.requestFocus();
    }

    boolean hasFocus() {
        return panel.hasFocus();
    }

    boolean isEntryFocused() {
        return tabs.hasFocus();
    }

    boolean canConnectFromSettings() {
        return appIntent() != null && activity.checkSelfPermission(TV_LISTINGS_PERMISSION)
                != PackageManager.PERMISSION_GRANTED;
    }

    void requestListingsPermission() {
        if (canConnectFromSettings()) {
            activity.requestPermissions(new String[]{TV_LISTINGS_PERMISSION}, PERMISSION_REQUEST);
        }
    }

    void refresh() {
        if (closed) return;
        final int request = ++generation;
        boolean installed = appIntent() != null;
        boolean allowed = activity.checkSelfPermission(TV_LISTINGS_PERMISSION) == PackageManager.PERMISSION_GRANTED;
        if (!installed || !allowed) {
            render(StremioMovieSource.state(installed, allowed, false, false), null);
            return;
        }
        worker.execute(() -> {
            Map<String, List<Movie>> found = readChannels();
            main.post(() -> {
                if (closed || request != generation) return;
                render(StremioMovieSource.state(true, true, found != null,
                        found != null && !found.isEmpty()), found);
            });
        });
    }

    private void render(ViewState next, Map<String, List<Movie>> found) {
        // Coming back from Stremio must not rebuild the shelf or drop remote focus if nothing changed.
        if (next == viewState && (next != ViewState.MOVIES || categories.equals(found))) return;
        View focused = panel.findFocus();
        Object focusKey = focused == null ? null : focused.getTag();
        boolean wasOnMovie = cards.hasFocus();
        viewState = next;
        posterGeneration++;
        categories.clear();
        if (found != null) {
            categories.putAll(found);
            rememberedMovies.keySet().retainAll(found.keySet());
        }
        tabs.removeAllViews();
        cards.removeAllViews();
        panel.setVisibility(next == ViewState.MOVIES ? View.VISIBLE : View.GONE);
        scroller.setVisibility(next == ViewState.MOVIES ? View.VISIBLE : View.GONE);
        // A shelf is content, not setup or status. The Stremio app remains in the dock.
        // Ask on demand from the launcher settings; never prompt on Home or consume an empty row.
        if (next != ViewState.MOVIES) return;
        showCategories();
        if (focused != null) {
            View replacement = focusKey == null ? null : panel.findViewWithTag(focusKey);
            if (replacement != null && replacement.requestFocus()) return;
            if (wasOnMovie && next == ViewState.MOVIES && focusMovie(selectedCategory)) return;
            focusEntry();
        }
    }

    private Map<String, List<Movie>> readChannels() {
        Map<Long, String> channelNames = new LinkedHashMap<>();
        try (Cursor cursor = activity.getContentResolver().query(
                TvContract.Channels.CONTENT_URI, new String[]{TvContract.Channels._ID,
                    "package_name", TvContract.Channels.COLUMN_DISPLAY_NAME,
                    TvContract.Channels.COLUMN_TYPE}, null, null, null)) {
            if (cursor == null) return null;
            while (cursor.moveToNext()) {
                if (!STREMIO.equals(value(cursor, "package_name"))
                        || !TvContract.Channels.TYPE_PREVIEW.equals(value(cursor, TvContract.Channels.COLUMN_TYPE))) continue;
                String name = value(cursor, TvContract.Channels.COLUMN_DISPLAY_NAME);
                int id = cursor.getColumnIndex(TvContract.Channels._ID);
                if (id >= 0 && name != null && !name.isEmpty()) channelNames.put(cursor.getLong(id), name);
            }
        } catch (RuntimeException ignored) {
            return null;
        }
        Map<String, List<Movie>> result = new LinkedHashMap<>();
        for (String name : channelNames.values()) result.put(name, new ArrayList<>());
        try (Cursor cursor = activity.getContentResolver().query(
                TvContract.PreviewPrograms.CONTENT_URI,
                new String[]{"_id", "package_name", "channel_id", "title", "poster_art_uri", "thumbnail_uri", "intent_uri", "type", "weight"},
                null, null, "weight DESC")) {
            if (cursor == null) return null;
            while (cursor.moveToNext()) {
                if (!StremioMovieSource.isStremioVideo(value(cursor, "package_name"), value(cursor, "type"))) continue;
                int channel = cursor.getColumnIndex("channel_id");
                if (channel < 0) continue;
                String name = channelNames.get(cursor.getLong(channel));
                List<Movie> items = result.get(name);
                if (items == null || items.size() >= MAX_ITEMS) continue;
                String title = value(cursor, "title");
                int id = cursor.getColumnIndex("_id");
                if (id < 0 || cursor.isNull(id) || title == null || title.trim().isEmpty()) continue;
                String thumbnail = value(cursor, "thumbnail_uri");
                String poster = value(cursor, "poster_art_uri");
                String artwork = artworkKey(poster) != null ? poster : thumbnail;
                items.add(new Movie(cursor.getLong(id), title, artwork, value(cursor, "intent_uri")));
            }
        } catch (RuntimeException ignored) {
            return null;
        }
        result.values().removeIf(List::isEmpty);
        return result;
    }

    private static String value(Cursor cursor, String name) {
        int index = cursor.getColumnIndex(name);
        return index < 0 || cursor.isNull(index) ? null : cursor.getString(index);
    }

    private void showCategories() {
        for (String name : categories.keySet()) {
            TextView tab = label(name, 15);
            tab.setTag("channel:" + name);
            tab.setMaxWidth(dp(230));
            tab.setSingleLine(true);
            tab.setEllipsize(android.text.TextUtils.TruncateAt.END);
            tab.setFocusable(true);
            tab.setPadding(dp(12), dp(6), dp(12), dp(6));
            tab.setOnFocusChangeListener((v, focused) -> updateTab(tab, focused));
            tab.setOnClickListener(v -> select(name));
            tab.setOnKeyListener((v, key, event) ->
                    event.getAction() == KeyEvent.ACTION_DOWN && key == KeyEvent.KEYCODE_DPAD_DOWN
                            && focusMovie(name));
            LinearLayout.LayoutParams tabSize = new LinearLayout.LayoutParams(-2, -1);
            tabSize.setMarginEnd(dp(8));
            tabs.addView(tab, tabSize);
        }
        String first = categories.containsKey(selectedCategory) ? selectedCategory
                : categories.containsKey("Continue Watching")
                        ? "Continue Watching" : categories.keySet().iterator().next();
        select(first);
    }

    private void updateTab(TextView tab, boolean focused) {
        boolean selected = selectedCategory != null && selectedCategory.contentEquals(tab.getText());
        tab.setSelected(selected);
        tab.setTextColor(selected || focused ? Color.WHITE : 0xC4FFFFFF);
        tab.setBackground(background(focused, selected));
    }

    private boolean focusMovie(String name) {
        if (name == null || viewState != ViewState.MOVIES) return false;
        select(name);
        int target = StremioMovieSource.focusIndex(categories.get(name), rememberedMovies.get(name));
        return target >= 0 && target < cards.getChildCount() && cards.getChildAt(target).requestFocus();
    }

    private void select(String name) {
        if (name.equals(selectedCategory) && cards.getChildCount() > 0) return;
        selectedCategory = name;
        posterGeneration++;
        for (int i = 0; i < tabs.getChildCount(); i++) {
            TextView tab = (TextView) tabs.getChildAt(i);
            updateTab(tab, tab.hasFocus());
        }
        cards.removeAllViews();
        List<Movie> items = categories.get(name);
        if (items == null) return;
        long availableArtwork = items.stream().filter(movie -> artworkKey(movie.poster) != null).count();
        boolean artRow = availableArtwork > 0;
        if ((activity.getApplicationInfo().flags & android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0) {
            android.util.Log.d("BirzPreviewArt", "artwork candidates " + availableArtwork + "/" + items.size());
        }
        ViewGroup.LayoutParams rowHeight = scroller.getLayoutParams();
        rowHeight.height = dp(artRow ? 159 : 100);
        scroller.setLayoutParams(rowHeight);
        for (int position = 0; position < items.size(); position++) {
            Movie item = items.get(position);
            FocusAnchor anchor = new FocusAnchor(item.id, position);
            LinearLayout card = new LinearLayout(activity);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setFocusable(true);
            card.setTag("movie:" + item.id);
            card.setBackground(background(false));
            LinearLayout.LayoutParams cardParams = new LinearLayout.LayoutParams(dp(168), dp(artRow ? 149 : 88));
            cardParams.setMargins(0, 0, dp(10), 0);
            cards.addView(card, cardParams);
            ImageView poster = new ImageView(activity);
            poster.setScaleType(ImageView.ScaleType.CENTER_CROP);
            poster.setVisibility(View.GONE);
            poster.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            card.addView(poster, new LinearLayout.LayoutParams(-1, dp(95)));
            TextView title = label(item.title, 15);
            title.setMaxLines(2);
            title.setEllipsize(android.text.TextUtils.TruncateAt.END);
            title.setPadding(dp(12), 0, dp(12), 0);
            card.addView(title, new LinearLayout.LayoutParams(-1, 0, 1));
            card.setContentDescription(item.title);
            card.setOnFocusChangeListener((v, focused) -> {
                if (focused) rememberedMovies.put(name, anchor);
                v.setBackground(background(focused));
            });
            card.setOnKeyListener((v, key, event) ->
                    event.getAction() == KeyEvent.ACTION_DOWN && key == KeyEvent.KEYCODE_DPAD_UP
                            && focusEntry());
            card.setOnClickListener(v -> open(item));
            String art = artworkKey(item.poster);
            if (art != null) loadPoster(art, poster);
        }
    }

    private Intent appIntent() {
        return activity.getPackageManager().getLeanbackLaunchIntentForPackage(STREMIO);
    }

    private void openApp() {
        Intent fallback = appIntent();
        if (fallback == null) {
            refresh();
            return;
        }
        try {
            activity.startActivity(fallback);
        } catch (ActivityNotFoundException | SecurityException ignored) {
            android.widget.Toast.makeText(activity, "Stremio can't be opened on this box",
                    android.widget.Toast.LENGTH_SHORT).show();
        }
    }

    private void open(Movie item) {
        if (item.intent != null) try {
            // Keep only the address. Do not forward supplied flags, components, selectors, extras
            // or actions. The freshly built intent can only be handled by the Stremio app.
            Uri uri = Intent.parseUri(item.intent, Intent.URI_INTENT_SCHEME).getData();
            if (uri != null && StremioMovieSource.isMovieLink(uri.getScheme(), uri.getHost(), uri.getUserInfo())) {
                activity.startActivity(new Intent(Intent.ACTION_VIEW, uri).setPackage(STREMIO));
                return;
            }
        } catch (Exception ignored) {
            // The source app may have changed a deep link since publishing its channel.
        }
        openApp();
    }

    private static String artworkKey(String source) {
        if (source == null) return null;
        Uri uri = Uri.parse(source);
        if (StremioMovieSource.isLocalPoster(uri.getScheme(), uri.getAuthority())) return source;
        return StremioMovieSource.publicArtworkUrl(source);
    }

    private void loadPoster(String source, ImageView target) {
        Bitmap cached = artworkCache.get(source);
        if (cached != null) {
            target.setImageBitmap(cached);
            target.setVisibility(View.VISIBLE);
            return;
        }
        final int request = posterGeneration;
        artworkWorker.execute(() -> {
            if (closed || request != posterGeneration) return;
            Bitmap image = null;
            try {
                Uri uri = Uri.parse(source);
                if (StremioMovieSource.isLocalPoster(uri.getScheme(), uri.getAuthority())) {
                    try (InputStream stream = activity.getContentResolver().openInputStream(uri)) {
                        if (stream != null) image = decodeSmall(stream);
                    }
                } else if (source.equals(StremioMovieSource.publicArtworkUrl(source))) {
                    java.net.HttpURLConnection connection = (java.net.HttpURLConnection) new java.net.URL(source).openConnection();
                    connection.setConnectTimeout(2000);
                    connection.setReadTimeout(2500);
                    connection.setInstanceFollowRedirects(false);
                    connection.setUseCaches(false);
                    connection.setRequestProperty("Accept", "image/*");
                    connection.setRequestProperty("Cookie", "");
                    try {
                        if (connection.getResponseCode() == 200) {
                            String type = connection.getContentType();
                            if (type != null && type.startsWith("image/")) {
                                try (InputStream stream = connection.getInputStream()) {
                                    image = decodeSmall(stream);
                                }
                            }
                        }
                    } finally {
                        connection.disconnect();
                    }
                }
            } catch (Exception ignored) {
                // Keep a readable card if artwork is missing or unavailable.
            }
            Bitmap result = image;
            main.post(() -> {
                if (!closed && request == posterGeneration && result != null) {
                    artworkCache.put(source, result);
                    target.setImageBitmap(result);
                    target.setVisibility(View.VISIBLE);
                } else if (result != null) result.recycle();
            });
        });
    }

    private static Bitmap decodeSmall(InputStream stream) throws Exception {
        ByteArrayOutputStream data = new ByteArrayOutputStream();
        byte[] part = new byte[8192];
        int total = 0;
        int count;
        while ((count = stream.read(part)) != -1) {
            total += count;
            if (total > 2 * 1024 * 1024) return null;
            data.write(part, 0, count);
        }
        byte[] bytes = data.toByteArray();
        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        BitmapFactory.decodeByteArray(bytes, 0, bytes.length, bounds);
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null;
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inSampleSize = 1;
        while (bounds.outWidth / options.inSampleSize > 250
                || bounds.outHeight / options.inSampleSize > 350) options.inSampleSize *= 2;
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.length, options);
    }

    private TextView label(String text, int size) {
        TextView view = new TextView(activity);
        view.setText(text);
        view.setTextColor(Color.WHITE);
        view.setTextSize(size);
        view.setGravity(Gravity.CENTER_VERTICAL);
        return view;
    }

    private static GradientDrawable background(boolean focused) {
        return background(focused, false);
    }

    private static GradientDrawable background(boolean focused, boolean selected) {
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(focused ? 0x50FFFFFF : selected ? 0xFF344A68 : 0x1FFFFFFF);
        shape.setCornerRadius(18);
        shape.setStroke(1, focused ? 0xCCFFFFFF : 0x40FFFFFF);
        return shape;
    }

    private static int dp(Activity activity, int value) {
        return (int) (value * activity.getResources().getDisplayMetrics().density + 0.5f);
    }

    private int dp(int value) {
        return dp(activity, value);
    }

    void close() {
        closed = true;
        generation++;
        worker.shutdownNow();
        artworkWorker.shutdownNow();
        artworkCache.evictAll();
    }

}
