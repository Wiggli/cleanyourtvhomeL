package com.wiggli.gozofootball;

import android.app.Activity;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.LruCache;
import android.view.Gravity;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ImageView;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static com.wiggli.gozofootball.MatchdayFeed.array;
import static com.wiggli.gozofootball.MatchdayFeed.child;

public final class MatchdayActivity extends Activity {
    private static final int INK = 0xfff4f7fc;
    private static final int MUTED = 0xffaebdce;
    private static final int ACCENT = 0xff84d5ff;
    private static final int LIVE = 0xff82e6ad;
    private static final int SURFACE = 0xff142941;
    private static final int SELECTED = 0xff174770;
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("EEE, d MMM", Locale.ENGLISH);
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm", Locale.ENGLISH);
    private static final DateTimeFormatter MATCH_DATE =
            DateTimeFormatter.ofPattern("EEE, d MMM 'at' HH:mm", Locale.ENGLISH);
    private enum Page { MATCHES, FAVOURITES, TABLES, SETTINGS, DETAILS, SEARCH }

    private final ExecutorService feed = Executors.newFixedThreadPool(5);
    private final ExecutorService images = Executors.newFixedThreadPool(3);
    private final LruCache<Integer, Bitmap> crests = new LruCache<>(64);
    private final Map<Integer, List<WeakReference<ImageView>>> crestRequests = new HashMap<>();
    private final Map<Integer, Long> crestRetry = new HashMap<>();
    private final LruCache<Integer, Bitmap> artwork = new LruCache<Integer, Bitmap>(9 * 1024 * 1024) {
        @Override protected int sizeOf(Integer id, Bitmap bitmap) { return bitmap.getByteCount(); }
    };
    private final Set<Integer> artworkPending = new HashSet<>();
    private GradientDrawable teamBanner;
    private final Runnable requestArtwork = this::fetchActiveBadges;
    private void fetchActiveBadges() {
        requestLargeBadge(homeBadge);
        requestLargeBadge(awayBadge);
    }
    private final Handler clock = new Handler(Looper.getMainLooper());
    private final Runnable liveTick = new Runnable() {
        @Override public void run() {
            if (pending == 0) {
                long now = System.currentTimeMillis();
                if (page == Page.MATCHES && hasActiveMatch(now)) loadDay(true);
                if (page == Page.DETAILS && active(selectedGame, now)) loadDetails(selectedGame, true);
            }
            clock.postDelayed(this, 60_000);
        }
    };
    private final List<Future<?>> requests = new ArrayList<>();
    private final Map<String, List<MatchdayFeed.Game>> games = new LinkedHashMap<>();
    private final Map<String, MatchdayFeed.Game> schedule = new LinkedHashMap<>();
    private final Set<Integer> favourites = new HashSet<>();
    private final Map<String, String> leagueNames = new LinkedHashMap<>();
    private LinearLayout controls, content, sidebar, pinned;
    private ScrollView scroll, sidebarScroll;
    private LocalDate date;
    private MatchFilter filter = MatchFilter.ALL;
    private Page page = Page.MATCHES;
    private Page returnPage = Page.MATCHES;
    private int returnListScroll;
    private Page settingsReturn = Page.MATCHES;
    private Page searchReturn = Page.FAVOURITES;
    private EditText teamQuery;
    private LinearLayout searchResultsPanel;
    private List<FootballConfig.Team> teamResults = new ArrayList<>();
    private MatchdayFeed.Game selectedGame;
    private JSONObject details;
    private JSONArray standings;
    private String tableLeague;
    private String detailTab = "Overview";
    private String competitionFilter;
    private int teamFilter;
    private boolean upcoming = true;
    private String settingsGroup = "Competitions";
    private StadiumView stadium;
    private final Set<String> missingScores = new HashSet<>();
    private int generation, pending;
    private final ScoreboardLoadStatus listStatus = new ScoreboardLoadStatus();

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN
                | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
        date = LocalDate.now();
        LinearLayout root = column();
        stadium = new StadiumView(this);
        root.setPadding(dp(34), dp(18), dp(34), dp(20));
        controls = column();
        root.addView(controls);
        LinearLayout body = row();
        body.setGravity(Gravity.TOP);
        root.addView(body, new LinearLayout.LayoutParams(-1, 0, 1));
        controls.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob) -> positionBadges());
        sidebarScroll = new ScrollView(this);
        sidebarScroll.setFocusable(false);
        sidebar = column();
        sidebarScroll.addView(sidebar);
        LinearLayout.LayoutParams sideParams = new LinearLayout.LayoutParams(dp(254), -1);
        sideParams.setMarginEnd(dp(20));
        body.addView(sidebarScroll, sideParams);
        scroll = new ScrollView(this);
        scroll.setFocusable(false);
        scroll.setFillViewport(false);
        content = column();
        scroll.addView(content);
        LinearLayout main = column();
        pinned = column();
        main.addView(pinned);
        main.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        body.addView(main, new LinearLayout.LayoutParams(0, -1, 1));
        stadium.addView(root);
        setContentView(stadium);
        showDay();
    }

    @Override protected void onResume() {
        super.onResume();
        stadium.motion(FootballConfig.preferences(this).getBoolean("motion", true));
        clock.postDelayed(liveTick, 60_000);
    }

    @Override protected void onPause() {
        clock.removeCallbacks(liveTick);
        stadium.motion(false);
        super.onPause();
    }

    @Override protected void onDestroy() {
        cancelRequests();
        feed.shutdownNow();
        clock.removeCallbacks(requestArtwork);
        images.shutdownNow();
        super.onDestroy();
    }

    @Override public boolean onKeyDown(int key, android.view.KeyEvent event) {
        if (key == android.view.KeyEvent.KEYCODE_MENU || key == android.view.KeyEvent.KEYCODE_SETTINGS) {
            settings();
            return true;
        }
        return super.onKeyDown(key, event);
    }

    @Override public void onBackPressed() {
        if (page == Page.SEARCH) {
            hideKeyboard();
            changePage(searchReturn);
            return;
        }
        if (page == Page.SETTINGS) {
            changePage(settingsReturn);
            return;
        }
        if (page == Page.DETAILS) {
            cancelRequests();
            page = returnPage;
            header();
            if (page == Page.FAVOURITES) renderSchedule();
            else renderDay();
            View previous = content.findViewWithTag(selectedGame.id);
            if (previous != null) previous.requestFocus();
            final int previousScroll = returnListScroll;
            Page restoredPage = page;
            scroll.post(() -> {
                if (page == restoredPage) scroll.scrollTo(0, previousScroll);
            });
            return;
        }
        if (page != Page.MATCHES) changePage(Page.MATCHES);
        else super.onBackPressed();
    }

    private void cancelRequests() {
        if (nextRequest != null) nextRequest.cancel(true);
        generation++;
        for (Future<?> request : requests) request.cancel(true);
        requests.clear();
        pending = 0;
        listStatus.cancelLoad();
    }

    private List<String> leagues() {
        SharedPreferences prefs = FootballConfig.preferences(this);
        List<String> enabled = new ArrayList<>();
        leagueNames.clear();
        for (FootballConfig.Competition competition : FootballConfig.competitions(prefs)) {
            leagueNames.put(competition.slug, competition.name);
            if (FootballConfig.isCompetitionEnabled(prefs, competition)) enabled.add(competition.slug);
        }
        favourites.clear();
        for (FootballConfig.Team team : FootballConfig.enabledTeams(prefs)) favourites.add(team.espnId);
        return enabled;
    }

    private String leagueName(String slug) {
        return leagueNames.getOrDefault(slug, FootballConfig.competitionName(slug));
    }

    private String leagueName(MatchdayFeed.Game game) {
        return leagueNames.getOrDefault(game.league, game.leagueLabel);
    }

    private void showDay() {
        loadDay(false);
    }

    private boolean hasActiveMatch(long now) {
        for (List<MatchdayFeed.Game> group : games.values()) {
            for (MatchdayFeed.Game game : group) {
                if (active(game, now)) return true;
            }
        }
        return false;
    }

    private static boolean active(MatchdayFeed.Game game, long now) {
        return LiveRefresh.shouldPoll(game.state, game.time, game.kickoffTbd, now);
    }

    private void loadDay(boolean inPlace) {
        cancelRequests();
        List<String> enabled = leagues();
        pending = enabled.size();
        if (!inPlace) {
            previews.clear();
            listStatus.clearList();
            games.clear();
            missingScores.clear();
            if (!enabled.contains(competitionFilter)) competitionFilter = null;
            for (String league : enabled) games.put(league, new ArrayList<>());
            header();
            renderDay();
        }
        final int token = generation;
        final LocalDate requestedDay = date;
        final java.time.ZoneId zone = java.time.ZoneId.systemDefault();
        for (String league : enabled) {
            requests.add(feed.submit(() -> {
                List<MatchdayFeed.Game> result = null;
                try {
                    result = MatchdayFeed.day(league, requestedDay, zone);
                } catch (Exception ignored) {}
                List<MatchdayFeed.Game> loaded = result;
                runOnUiThread(() -> {
                    if (generation != token) return;
                    if (loaded != null) {
                        games.put(league, loaded);
                        missingScores.remove(league);
                    } else {
                        missingScores.add(league);
                        listStatus.requestFailed();
                    }
                    if (--pending == 0) {
                        listStatus.finishList();
                        View focused = getCurrentFocus();
                        Object tag = focused == null ? null : focused.getTag();
                        List<String> previousRows = matchdayRowIds();
                        int previousIndex = previousRows.indexOf(tag);
                        boolean sidebarFocused = sidebar.hasFocus();
                        int position = scroll.getScrollY();
                        int rowInViewport = previousIndex < 0 ? 0 : focused.getTop() - position;
                        renderDay();
                        if (initialFocus != null) {
                            if (tag == null || "Matches".equals(tag)) focusSidebar(initialFocus);
                            initialFocus = null;
                        }
                        if (inPlace) {
                            if (previousIndex >= 0) {
                                String target = MatchdayFocus.replacement((String) tag, previousIndex, matchdayRowIds());
                                View replacement = target == null ? controls.findViewWithTag(filter.label)
                                        : content.findViewWithTag(target);
                                if (replacement != null) {
                                    replacement.requestFocus();
                                    if (target != null) scroll.post(() -> {
                                        if (generation == token && page == Page.MATCHES && replacement.hasFocus()) {
                                            int bottomLimit = Math.max(0, scroll.getHeight() - replacement.getHeight());
                                            int visibleOffset = Math.max(0, Math.min(rowInViewport, bottomLimit));
                                            scroll.scrollTo(0, replacement.getTop() - visibleOffset);
                                        }
                                    });
                                }
                            } else if (sidebarFocused) {
                                View previous = tag == null ? null : sidebar.findViewWithTag(tag);
                                if (previous == null) previous = sidebar.findViewWithTag("league:null");
                                if (previous != null) previous.requestFocus();
                            } else {
                                scroll.post(() -> {
                                    if (generation == token && page == Page.MATCHES && !content.hasFocus()) {
                                        scroll.scrollTo(0, position);
                                    }
                                });
                            }
                        }
                    }
                });
            }));
        }
    }

    private List<String> matchdayRowIds() {
        List<String> ids = new ArrayList<>();
        for (int i = 0; i < content.getChildCount(); i++) {
            Object tag = content.getChildAt(i).getTag();
            if (tag instanceof String && content.getChildAt(i).getTag(R.id.matchday_fixture) != null) ids.add((String) tag);
        }
        return ids;
    }

    private void positionBadges() {
        if (page == Page.DETAILS || controls.getChildCount() == 0 || stadium.getWidth() == 0) return;
        LinearLayout tabs = (LinearLayout) controls.getChildAt(0);
        if (tabs.getChildCount() < 2) return;
        float unit = 960f / stadium.getWidth();
        float start = 205;
        float end = (controls.getLeft() + tabs.getChildAt(1).getLeft()) * unit;
        if (page == Page.MATCHES && controls.getChildCount() > 1) {
            LinearLayout dates = (LinearLayout) controls.getChildAt(1);
            View gap = dates.findViewWithTag("badge-space");
            if (gap != null) {
                start = (controls.getLeft() + gap.getLeft()) * unit;
                end = Math.min(end, (controls.getLeft() + gap.getRight()) * unit);
            }
        }
        stadium.headerSpace(start, end, controls.getBottom() * 540f / stadium.getHeight());
    }

    private void header() {
        stadium.details(page == Page.DETAILS);
        controls.removeAllViews();
        LinearLayout tabs = row();
        tabs.setPadding(0, 0, 0, dp(page == Page.MATCHES ? 4 : 9));
        controls.addView(tabs);
        String title = page == Page.DETAILS ? leagueName(selectedGame)
                : page == Page.FAVOURITES ? "My teams" : page == Page.SETTINGS ? "Settings"
                : page == Page.TABLES ? "Standings" : page == Page.SEARCH ? "Find a team" : "Matchday";
        TextView masthead = label(title, page == Page.DETAILS ? 22 : 29, INK, true);
        masthead.setMaxLines(2);
        masthead.setEllipsize(android.text.TextUtils.TruncateAt.END);
        addWeighted(tabs, masthead);
        sidebarScroll.setVisibility(page == Page.DETAILS || page == Page.SEARCH ? View.GONE : View.VISIBLE);
        if (page == Page.SEARCH) {
            button(tabs, "‹ Back", false, this::onBackPressed);
            return;
        }
        if (page == Page.DETAILS) {
            button(tabs, "‹ Back", false, this::onBackPressed);
            for (String tab : new String[]{"Overview", "Timeline", "Lineups", "Stats"}) {
                if (tab.equals("Timeline") && "pre".equals(selectedGame.state)) continue;
                button(tabs, tab, tab.equals(detailTab), () -> {
                    detailTab = tab;
                    header();
                    renderDetails();
                });
            }
            return;
        }
        button(tabs, "Matches", page == Page.MATCHES, () -> changePage(Page.MATCHES));
        button(tabs, "Favourites", page == Page.FAVOURITES, () -> changePage(Page.FAVOURITES));
        button(tabs, "Tables", page == Page.TABLES, () -> changePage(Page.TABLES));
        button(tabs, "Settings", page == Page.SETTINGS, this::settings);
        if (page == Page.MATCHES) {
            LinearLayout days = row();
            days.setPadding(0, 0, 0, dp(7));
            controls.addView(days);
            button(days, "‹", false, () -> selectDay(date.minusDays(1))).setContentDescription("Previous day");
            TextView calendar = button(days, "matchday:date", false, this::pickDate);
            calendar.setText(MatchdayHeader.date(date, LocalDate.now()) + "  ▾");
            calendar.setContentDescription("Choose date, " + MatchdayHeader.date(date, LocalDate.now()));
            button(days, "›", false, () -> selectDay(date.plusDays(1))).setContentDescription("Next day");
            if (!date.equals(LocalDate.now())) button(days, "Today", false, () -> selectDay(LocalDate.now()));
            View gap = new View(this);
            gap.setTag("badge-space");
            gap.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob) -> positionBadges());
            days.addView(gap, new LinearLayout.LayoutParams(0, 1, 1));
            for (MatchFilter choice : MatchFilter.values()) {
                button(days, choice.label, choice == filter, () -> {
                    filter = choice;
                    header();
                    renderDay();
                });
            }
        } else if (page == Page.FAVOURITES) {
            LinearLayout tabsRow = row();
            controls.addView(tabsRow);
            tabsRow.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
            button(tabsRow, "Upcoming", upcoming, () -> scheduleMode(true));
            button(tabsRow, "Results", !upcoming, () -> scheduleMode(false));
        }
    }

    private void selectDay(LocalDate day) {
        if (day.equals(date)) return;
        date = day;
        filter = MatchFilter.ALL;
        showDay();
    }

    private void pickDate() {
        android.app.DatePickerDialog dialog = new android.app.DatePickerDialog(
                this, android.R.style.Theme_DeviceDefault_Dialog_Alert,
                (picker, year, month, day) -> selectDay(LocalDate.of(year, month + 1, day)),
                date.getYear(), date.getMonthValue() - 1, date.getDayOfMonth());
        dialog.setOnDismissListener(window -> {
            View button = controls.findViewWithTag("matchday:date");
            if (button != null && page == Page.MATCHES) button.requestFocus();
        });
        dialog.show();
    }

    private String initialFocus = "league:null";
    private Future<?> nextRequest;
    private final Map<String, List<MatchdayFeed.Game>> previews = new HashMap<>();

    private void groupLabel(String title) {
        TextView divider = label(title, 15, ACCENT, true);
        divider.setPadding(dp(10), dp(9), 0, dp(4));
        sidebar.addView(divider);
    }

    private void competition(String slug, Integer count, boolean shortcut) {
        String tag = (shortcut ? "star:" : "league:") + slug;
        String title = leagueName(slug);
        String value = count == null ? "Off" : missingScores.contains(slug) ? "?" : count.toString();
        sidebarAction(tag, title, value, slug.equals(competitionFilter) && !shortcut, () -> {
            competitionFilter = slug;
            if (count == null) {
                FootballConfig.preferences(this).edit().putBoolean("competition_" + slug, true).apply();
                initialFocus = tag;
                showDay();
                return;
            }
            renderDay();
            focusSidebar(tag);
        });
    }

    private void competitionList(Map<String, Integer> counts) {
        Map<String, String> sections = CompetitionMenu.sections(leagueNames.keySet());
        SharedPreferences prefs = FootballConfig.preferences(this);
        boolean first = true;
        for (String slug : sections.keySet()) {
            if (!prefs.getBoolean("star_" + slug, false)) continue;
            if (first) groupLabel("★  Favourites");
            first = false;
            competition(slug, counts.get(slug), true);
        }
        String group = "";
        for (Map.Entry<String, String> entry : sections.entrySet()) {
            if (!group.equals(entry.getValue())) {
                group = entry.getValue();
                groupLabel(group);
            }
            competition(entry.getKey(), counts.get(entry.getKey()), false);
        }
        sidebarAction("manage", "Edit competitions", "›", false, () -> {
            settingsGroup = "Competitions";
            settings();
            focusSidebar("settings:Competitions");
        });
        if (competitionFilter != null) {
            String slug = competitionFilter;
            String key = "star_" + slug;
            boolean saved = prefs.getBoolean(key, false);
            LinearLayout bar = row();
            addWeighted(bar, label(leagueName(slug), 21, INK, true));
            button(bar, saved ? "★  Remove from favourites" : "☆  Add to favourites", saved, () -> {
                prefs.edit().putBoolean(key, !saved).apply();
                renderDay();
                focusSidebar((saved ? "league:" : "star:") + slug);
            });
            pinned.addView(bar);
        }
    }

    private void showNext() {
        String slug = competitionFilter;
        LocalDate day = date;
        String key = slug + day;
        if (previews.containsKey(key)) {
            displayNext(previews.get(key));
            return;
        }
        TextView loading = label("Looking for the next fixtures…", 16, MUTED, false);
        content.addView(loading);
        nextRequest = feed.submit(() -> {
            List<MatchdayFeed.Game> result;
            try {
                result = MatchdayFeed.nextFixtures(slug, day, java.time.ZoneId.systemDefault());
            } catch (Exception ignored) {
                result = null;
            }
            List<MatchdayFeed.Game> loaded = result;
            runOnUiThread(() -> {
                if (loading.getParent() != content || page != Page.MATCHES || isDestroyed()) return;
                content.removeView(loading);
                if (loaded == null) {
                    note("Next fixtures unavailable.");
                    contentAction("Try again", () -> { renderDay(); focusSidebar("league:" + slug); });
                    return;
                }
                previews.put(key, loaded);
                displayNext(loaded);
            });
        });
    }

    private void displayNext(List<MatchdayFeed.Game> fixtures) {
        if (fixtures.isEmpty()) {
            note("No upcoming fixtures listed through " + date.plusMonths(3)
                    .format(DateTimeFormatter.ofPattern("MMMM yyyy", Locale.ENGLISH)) + ".");
            return;
        }
        LocalDate next = Instant.ofEpochMilli(fixtures.get(0).time)
                .atZone(java.time.ZoneId.systemDefault()).toLocalDate();
        TextView nextDate = label("Next fixtures   ·   " + DAY.format(next), 18, ACCENT, true);
        nextDate.setPadding(0, dp(4), 0, dp(8));
        pinned.addView(nextDate);
        lightTeams(fixtures.get(0).homeId, fixtures.get(0).awayId);
        for (MatchdayFeed.Game game : fixtures) matchdayFixture(game, isFavourite(game));
    }

    private void changePage(Page next) {
        if (page == next) return;
        initialFocus = null;
        page = next;
        switch (next) {
            case TABLES: showTable(null); break;
            case FAVOURITES: showSchedule(); break;
            case SETTINGS: cancelRequests(); header(); renderSettings(); break;
            default: showDay(); break;
        }
    }

    private void settings() {
        if (page == Page.SEARCH) hideKeyboard();
        if (page == Page.SETTINGS) return;
        settingsReturn = page == Page.DETAILS ? returnPage : page == Page.SEARCH ? searchReturn : page;
        changePage(Page.SETTINGS);
        View tab = controls.findViewWithTag("Settings");
        if (tab != null) tab.requestFocus();
    }

    private void renderDay() {
        resetContent();
        resetSidebar("Competitions  ·  " + leagueNames.size());
        if (pending > 0) {
            heading("Loading matches…", "");
            return;
        }
        if (!games.containsKey(competitionFilter)) competitionFilter = null;
        List<MatchdayFeed.Game> visible = new ArrayList<>();
        Map<String, Integer> counts = new LinkedHashMap<>();
        int[] totals = new int[MatchFilter.values().length];
        int total = 0;
        for (Map.Entry<String, List<MatchdayFeed.Game>> entry : games.entrySet()) {
            boolean selected = competitionFilter == null || competitionFilter.equals(entry.getKey());
            int count = 0;
            for (MatchdayFeed.Game game : entry.getValue()) {
                if (selected) {
                    for (MatchFilter choice : MatchFilter.values()) {
                        if (choice.includes(game.state)) totals[choice.ordinal()]++;
                    }
                }
                if (!filter.includes(game.state)) continue;
                count++;
                if (selected) visible.add(game);
            }
            total += count;
            counts.put(entry.getKey(), count);
        }
        for (MatchFilter choice : MatchFilter.values()) {
            TextView tab = controls.findViewWithTag(choice.label);
            int number = totals[choice.ordinal()];
            tab.setText(choice == MatchFilter.LIVE && number > 0 ? "●  Live  " + number : choice.label);
            tab.setContentDescription(choice.label + ", " + number + " matches");
            if (choice == MatchFilter.LIVE && number > 0) tab.setTextColor(LIVE);
        }
        sidebarAction("league:null", "All competitions", Integer.toString(total),
                competitionFilter == null, () -> {
                    competitionFilter = null;
                    renderDay();
                    focusSidebar("league:null");
                });
        competitionList(counts);
        boolean failed = competitionFilter == null ? listStatus.displayedFailures() > 0
                : missingScores.contains(competitionFilter);
        if (failed) {
            note(visible.isEmpty() ? "Some scores are unavailable." : "Some scores may be out of date.");
            contentAction("Try again", this::showDay);
        }
        visible.sort(Comparator.comparingInt((MatchdayFeed.Game g) -> "in".equals(g.state) ? 0
                : isFavourite(g) ? 1 : "pre".equals(g.state) ? 2 : 3).thenComparingLong(g -> g.time));
        if (visible.isEmpty()) {
            if (failed) return;
            boolean empty = competitionFilter != null && games.get(competitionFilter).isEmpty();
            if (empty && (filter == MatchFilter.ALL || filter == MatchFilter.UPCOMING)) {
                TextView dayNote = label("No matches on " + DAY.format(date) + ".", 16, MUTED, false);
                dayNote.setPadding(0, dp(6), 0, dp(6));
                pinned.addView(dayNote);
                showNext();
                return;
            }
            heading(filter == MatchFilter.LIVE ? "No live matches" : "No matching games", "");
            if (filter != MatchFilter.ALL || competitionFilter != null) {
                contentAction("Show all matches", () -> {
                    filter = MatchFilter.ALL;
                    competitionFilter = null;
                    header();
                    renderDay();
                    focusSidebar("league:null");
                });
            } else if (games.isEmpty()) contentAction("Choose competitions", this::settings);
            else contentAction("See upcoming fixtures", () -> changePage(Page.FAVOURITES));
            return;
        }
        LinearLayout labels = row();
        labels.setPadding(dp(16), dp(6), dp(16), dp(10));
        addWeighted(labels, centred("Home", 15, MUTED));
        addFixed(labels, centred("Time / score", 15, MUTED), 142);
        addWeighted(labels, centred("Away", 15, MUTED));
        content.addView(labels);
        lightTeams(visible.get(0).homeId, visible.get(0).awayId);
        for (MatchdayFeed.Game game : visible) matchdayFixture(game, isFavourite(game));
    }

    private boolean isFavourite(MatchdayFeed.Game game) {
        return favourites.contains(game.homeId) || favourites.contains(game.awayId);
    }

    private void scheduleMode(boolean future) {
        if (upcoming == future) return;
        upcoming = future;
        showSchedule();
    }

    private void showSchedule() {
        cancelRequests();
        listStatus.clearList();
        schedule.clear();
        leagues();
        SharedPreferences prefs = FootballConfig.preferences(this);
        Map<FootballConfig.Team, List<String>> selected = new LinkedHashMap<>();
        for (FootballConfig.Team team : FootballConfig.enabledTeams(prefs)) {
            List<String> competitions = FootballConfig.enabledCompetitions(prefs, team);
            selected.put(team, competitions);
            pending += competitions.size();
        }
        if (!favourites.contains(teamFilter)) teamFilter = 0;
        header();
        renderSchedule();
        final int token = generation;
        final boolean future = upcoming;
        for (Map.Entry<FootballConfig.Team, List<String>> entry : selected.entrySet()) {
            int team = entry.getKey().espnId;
            for (String competition : entry.getValue()) {
                requests.add(feed.submit(() -> {
                    List<MatchdayFeed.Game> result = null;
                    try {
                        result = MatchdayFeed.schedule(competition, team, future);
                    } catch (Exception ignored) {}
                    List<MatchdayFeed.Game> loaded = result;
                    runOnUiThread(() -> {
                        if (token != generation) return;
                        if (loaded == null) listStatus.requestFailed();
                        else for (MatchdayFeed.Game game : loaded) {
                            if (FootballConfig.isCompetitionEnabled(prefs, game.league)) schedule.put(game.id, game);
                        }
                        if (--pending == 0) {
                            listStatus.finishList();
                            View focused = getCurrentFocus();
                            Object tag = focused == null ? null : focused.getTag();
                            renderSchedule();
                            if (tag instanceof String) focusSidebar((String) tag);
                        }
                    });
                }));
            }
        }
    }

    private void renderSchedule() {
        resetContent();
        resetSidebar("Following");
        sidebarAction("team:all", "All favourites", "", teamFilter == 0, () -> filterTeam(0, "team:all"));
        for (FootballConfig.Team team : FootballConfig.teams(FootballConfig.preferences(this))) {
            if (!favourites.contains(team.espnId)) continue;
            String tag = "team:" + team.espnId;
            sidebarAction(tag, team.label(), "", teamFilter == team.espnId,
                    () -> filterTeam(team.espnId, tag));
        }
        sidebarAction("team:add", "＋ Add a team", "", false, this::openTeamSearch);
        if (pending > 0) {
            note(upcoming ? "Loading fixtures…" : "Loading results…");
            return;
        }
        List<MatchdayFeed.Game> ordered = new ArrayList<>();
        for (MatchdayFeed.Game game : schedule.values()) {
            if (teamFilter == 0 || game.homeId == teamFilter || game.awayId == teamFilter) ordered.add(game);
        }
        Comparator<MatchdayFeed.Game> byTime = Comparator.comparingLong(game -> game.time);
        ordered.sort(upcoming ? byTime : byTime.reversed());
        boolean partialFailure = listStatus.displayedFailures() > 0;
        if (partialFailure) {
            note("Some team schedules couldn’t load.");
            contentAction("Retry schedules", () -> {
                showSchedule();
                focusSidebar(teamFilter == 0 ? "team:all" : "team:" + teamFilter);
            });
        }
        LocalDate today = LocalDate.now();
        LocalDate group = null;
        for (MatchdayFeed.Game game : ordered.subList(0, Math.min(32, ordered.size()))) {
            LocalDate day = Instant.ofEpochMilli(game.time).atZone(java.time.ZoneId.systemDefault()).toLocalDate();
            if (!day.equals(group)) {
                section(SchedulePresentation.dayLabel(day, today));
                group = day;
            }
            matchdayFixture(game, false);
        }
        if (ordered.isEmpty()) note(SchedulePresentation.empty(upcoming, partialFailure));
    }

    private void filterTeam(int team, String tag) {
        teamFilter = team;
        renderSchedule();
        focusSidebar(tag);
    }

    private void matchdayFixture(MatchdayFeed.Game game, boolean favourite) {
        LinearLayout fixture = row();
        fixture.setTag(game.id);
        fixture.setTag(R.id.matchday_fixture, Boolean.TRUE);
        fixture.setPadding(dp(16), dp(6), dp(16), dp(6));
        fixture.setMinimumHeight(dp(63));
        fixture.setBackground(matchRowSurface());
        lift(fixture);
        fixture.setOnFocusChangeListener((v, focused) -> {
            if (focused) lightTeams(game.homeId, game.awayId);
        });
        fixture.setFocusable(true);
        fixture.setOnClickListener(view -> openGame(game));

        String kickoff = kickoff(game);
        String phase = MatchRowText.phase(game.state, game.status, kickoff);
        boolean live = "in".equals(game.state);
        String main = MatchdayHeader.fixtureMain(game.state, kickoff, phase, game.homeScore, game.awayScore);
        String statusText = MatchdayHeader.fixtureStatus(game.state, kickoff, phase, main);
        String league = leagueName(game);
        String leagueText = MatchdayHeader.fixtureLeague(league, page == Page.MATCHES && competitionFilter != null, favourite);
        fixture.setContentDescription(league + ", " + game.home + " vs " + game.away + ", " + main
                + (statusText.isEmpty() ? "" : ", " + statusText) + (favourite ? ", favourite" : ""));

        // Symmetric team cells keep the scoreboard centred across the fixture, whatever the league name.
        addWeighted(fixture, fixtureTeam(game.home, game.homeId, true));
        LinearLayout middle = column();
        middle.setGravity(Gravity.CENTER);
        TextView score = centred(main, 22, live ? LIVE : INK);
        score.setFontFeatureSettings("tnum");
        score.setIncludeFontPadding(false);
        score.setMaxLines(2);
        score.setEllipsize(android.text.TextUtils.TruncateAt.END);
        middle.addView(score);
        if ("Full-time".equals(statusText) && !leagueText.isEmpty() && leagueText.length() <= 14) {
            leagueText = "FT  ·  " + leagueText;
            statusText = "";
        }
        if (!statusText.isEmpty() && !"Kickoff".equals(statusText)) {
            TextView status = centred(statusText, 13, live ? LIVE : INK);
            status.setIncludeFontPadding(false);
            status.setMaxLines(2);
            status.setEllipsize(android.text.TextUtils.TruncateAt.END);
            middle.addView(status);
        }
        if (!leagueText.isEmpty()) {
            TextView caption = centred(leagueText, 14, favourite ? 0xffffce7b : MUTED);
            caption.setIncludeFontPadding(false);
            caption.setSingleLine(true);
            caption.setEllipsize(android.text.TextUtils.TruncateAt.END);
            caption.setMaxWidth(dp(140));
            middle.addView(caption);
        }
        fixture.addView(middle, new LinearLayout.LayoutParams(dp(142), -2));
        addWeighted(fixture, fixtureTeam(game.away, game.awayId, false));

        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.bottomMargin = dp(4);
        content.addView(fixture, params);
    }

    private LinearLayout fixtureTeam(String team, int id, boolean home) {
        LinearLayout side = row();
        TextView name = label(team, 18, INK, true);
        name.setGravity(home ? Gravity.END : Gravity.START);
        name.setMaxLines(2);
        name.setEllipsize(android.text.TextUtils.TruncateAt.END);
        View crest = crestView(team, id);
        LinearLayout.LayoutParams logo = new LinearLayout.LayoutParams(dp(29), dp(29));
        logo.setMarginStart(dp(home ? 9 : 0));
        logo.setMarginEnd(dp(home ? 0 : 9));
        if (home) {
            addWeighted(side, name);
            side.addView(crest, logo);
        } else {
            side.addView(crest, logo);
            addWeighted(side, name);
        }
        return side;
    }

    private StateListDrawable matchRowSurface() {
        GradientDrawable normal = plate(0xed1c324b, 0xe50e1d32, 0x313f719a);
        GradientDrawable focused = plate(0xff346da3, 0xff123659, 0xffcbf2ff);
        StateListDrawable states = new StateListDrawable();
        states.addState(new int[]{android.R.attr.state_focused}, focused);
        states.addState(new int[]{}, normal);
        return states;
    }

    private String kickoff(MatchdayFeed.Game game) {
        return game.kickoffTbd ? "TBD"
                : TIME.format(Instant.ofEpochMilli(game.time).atZone(java.time.ZoneId.systemDefault()));
    }

    private void openGame(MatchdayFeed.Game game) {
        cancelRequests();
        returnPage = page;
        returnListScroll = scroll.getScrollY();
        page = Page.DETAILS;
        selectedGame = game;
        detailTab = "pre".equals(game.state) ? "Overview" : "Timeline";
        details = null;
        pending = 1;
        header();
        renderDetails();
        View tab = controls.findViewWithTag(detailTab);
        if (tab != null) tab.requestFocus();
        loadDetails(game, false);
    }

    private void loadDetails(MatchdayFeed.Game game, boolean inPlace) {
        requests.removeIf(Future::isDone);
        pending = 1;
        final int token = generation;
        requests.add(feed.submit(() -> {
            JSONObject result = null;
            try { result = MatchdayFeed.details(game); } catch (Exception ignored) {}
            JSONObject loaded = result;
            runOnUiThread(() -> {
                if (token != generation) return;
                pending = 0;
                if (loaded == null && inPlace) return;
                details = loaded;
                if (loaded != null) {
                    selectedGame = MatchdayFeed.updatedGame(game, loaded);
                    if ("pre".equals(game.state) != "pre".equals(selectedGame.state)) header();
                }
                int position = scroll.getScrollY();
                boolean restoreFocus = scroll.hasFocus();
                View focused = scroll.findFocus();
                Object eventKey = focused == null ? null : focused.getTag();
                renderDetails();
                if (inPlace) {
                    View event = eventKey == null ? null : content.findViewWithTag(eventKey);
                    if (restoreFocus) (event == null ? scroll : event).requestFocus();
                    scroll.post(() -> {
                        if (generation == token && page == Page.DETAILS) scroll.scrollTo(0, position);
                    });
                }
            });
        }));
    }

    private void renderDetails() {
        resetContent();

        MatchDetailPresentation presentation = MatchDetailPresentation.from(selectedGame.state,
                selectedGame.score, selectedGame.status, selectedGame.kickoffTbd);
        LinearLayout hero = row();
        hero.setGravity(Gravity.CENTER_VERTICAL);
        hero.setPadding(dp(10), dp(10), dp(10), dp(10));
        GradientDrawable banner = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
                new int[]{stadium.tint(true), 0xff0e1e34, stadium.tint(false)});
        banner.setCornerRadius(dp(12));
        banner.setStroke(1, 0x5087b4da);
        hero.setElevation(dp(4));
        teamBanner = banner;
        hero.setBackground(banner);
        addWeighted(hero, featuredTeam(selectedGame.home, selectedGame.homeId));
        LinearLayout result = column();
        result.setGravity(Gravity.CENTER);
        boolean pre = "pre".equals(selectedGame.state);
        String score = pre ? MatchdayHeader.fixtureMain("pre", kickoff(selectedGame),
                MatchRowText.phase("pre", selectedGame.status, kickoff(selectedGame)), "", "") : presentation.score;
        TextView scoreboard = centred(score, score.length() > 9 ? 21 : 34, INK);
        scoreboard.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        result.addView(scoreboard);
        java.time.ZonedDateTime matchTime = Instant.ofEpochMilli(selectedGame.time)
                .atZone(java.time.ZoneId.systemDefault());
        TextView phase = centred(pre ? DAY.format(matchTime) : presentation.status, 16, presentation.live ? LIVE : MUTED);
        phase.setPadding(0, dp(3), 0, 0);
        result.addView(phase);
        result.setPadding(dp(8), 0, dp(8), 0);
        hero.addView(result, new LinearLayout.LayoutParams(dp(202), -2));
        addWeighted(hero, featuredTeam(selectedGame.away, selectedGame.awayId));
        if (!"Lineups".equals(detailTab) || pending > 0 || details == null) addCard(content, hero);

        if (pending > 0) { note("Loading match details…"); return; }
        if (details == null) {
            note("Match details are unavailable.");
            contentAction("Retry match details", () -> {
                if (pending != 0) return;
                View currentTab = controls.findViewWithTag(detailTab);
                if (currentTab != null) currentTab.requestFocus();
                pending = 1;
                renderDetails();
                loadDetails(selectedGame, false);
            });
            return;
        }
        switch (detailTab) {
            case "Overview": overview(matchTime); break;
            case "Lineups": lineups(); break;
            case "Stats": stats(); break;
            default: timeline(); break;
        }
        allowScrollFocus();
    }

    private void overview(java.time.ZonedDateTime matchTime) {
        JSONObject venue = child(child(details, "gameInfo"), "venue");
        String stadium = venue.optString("fullName").trim();
        String city = child(venue, "address").optString("city").trim();
        String location = stadium.isEmpty() ? city : stadium + (city.isEmpty() ? "" : " · " + city);
        String dateLabel = selectedGame.kickoffTbd ? DAY.format(matchTime) : MATCH_DATE.format(matchTime);
        if (!"pre".equals(selectedGame.state)) location = dateLabel + (location.isEmpty() ? "" : "    ·    " + location);
        if (!location.isEmpty()) {
            TextView info = centred(location, 15, MUTED);
            info.setPadding(0, 0, 0, dp(8));
            content.addView(info);
        }
        LinearLayout form = row();
        form.setGravity(Gravity.TOP);
        boolean home = formColumn(form, selectedGame.homeId, selectedGame.home);
        boolean away = formColumn(form, selectedGame.awayId, selectedGame.away);
        if (home || away) {
            section("Last five matches   ·   Newest first");
            addCard(content, form);
        }
        boolean history = meetings();
        if (!home && !away && !history) note("No previous results available for these teams.");
    }

    private boolean formColumn(LinearLayout parent, int club, String name) {
        LinearLayout side = column();
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, -2, 1);
        if (parent.getChildCount() > 0) params.setMarginStart(dp(14));
        parent.addView(side, params);
        String record = leagueRecord(club);
        LinearLayout heading = row();
        heading.setPadding(dp(10), dp(6), dp(10), dp(6));
        addWeighted(heading, label(name, 16, INK, true));
        if (!record.isEmpty()) heading.addView(label(record, 14, ACCENT, true));
        side.addView(heading);
        List<JSONObject> results = new ArrayList<>();
        JSONArray teams = array(details, "lastFiveGames");
        for (int i = 0; i < teams.length(); i++) {
            JSONObject team = teams.optJSONObject(i);
            if (child(team, "team").optInt("id", -1) != club) continue;
            JSONArray events = array(team, "events");
            for (int j = 0; j < events.length(); j++) {
                JSONObject event = events.optJSONObject(j);
                if (event != null && !selectedGame.id.equals(event.optString("id"))) results.add(event);
            }
        }
        results.sort(Comparator.comparing((JSONObject e) -> e.optString("gameDate")).reversed());
        int count = 0;
        for (JSONObject event : results) {
            String result = FormResult.outcome(event.optString("gameResult"));
            String score = FormResult.score(club, event.optInt("homeTeamId"), event.optInt("awayTeamId"),
                    event.optString("homeTeamScore"), event.optString("awayTeamScore"));
            String opponent = child(event, "opponent").optString("displayName");
            if (result.isEmpty() || opponent.isEmpty() || score.isEmpty()) continue;
            LinearLayout line = row();
            line.setMinimumHeight(dp(34));
            line.setBackgroundColor(count % 2 == 0 ? 0xff142c45 : 0xff10243a);
            int colour = result.equals("Won") ? LIVE : result.equals("Lost") ? 0xffffaaa5 : 0xffffcf86;
            addFixed(line, centred(result, 14, colour), 60);
            addWeighted(line, label(opponent, 15, INK, false));
            addFixed(line, centred(score, 16, INK), 66);
            side.addView(line);
            if (++count == 5) break;
        }
        if (count == 0) side.addView(label("No recent results", 15, MUTED, false));
        return count > 0 || !record.isEmpty();
    }

    private String leagueRecord(int club) {
        JSONArray groups = array(child(details, "standings"), "groups");
        for (int i = 0; i < groups.length(); i++) {
            JSONArray entries = array(child(groups.optJSONObject(i), "standings"), "entries");
            for (int j = 0; j < entries.length(); j++) {
                JSONObject team = entries.optJSONObject(j);
                if (team == null || team.optInt("id", -1) != club) continue;
                JSONArray values = array(team, "stats");
                String rank = statValue(values, "rank");
                String points = statValue(values, "points");
                if (rank.matches("[0-9]+") && points.matches("-?[0-9]+")) return "#" + rank + "   ·   " + points + " pts";
            }
        }
        return "";
    }

    private boolean meetings() {
        JSONArray series = array(details, "seasonseries");
        boolean found = false;
        for (int i = 0; i < series.length(); i++) {
            JSONObject item = series.optJSONObject(i);
            if (!"head-to-head".equals(MatchdayFeed.object(item, "type"))) continue;
            JSONArray events = array(item, "events");
            for (int j = 0; j < events.length(); j++) {
                JSONObject event = events.optJSONObject(j);
                if (event == null || !"post".equals(event.optString("status"))
                        || selectedGame.id.equals(event.optString("id"))) continue;
                JSONArray teams = array(event, "competitors");
                JSONObject home = null, away = null;
                for (int k = 0; k < teams.length(); k++) {
                    JSONObject team = teams.optJSONObject(k);
                    if ("home".equals(MatchdayFeed.object(team, "homeAway"))) home = team;
                    if ("away".equals(MatchdayFeed.object(team, "homeAway"))) away = team;
                }
                if (home == null || away == null) continue;
                String left = MatchdayFeed.score(home), right = MatchdayFeed.score(away);
                if (left.isEmpty() || right.isEmpty()) continue;
                String day;
                try {
                    day = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH)
                            .format(Instant.parse(event.optString("date")).atZone(java.time.ZoneId.systemDefault()));
                } catch (java.time.DateTimeException ignored) { continue; }
                if (!found) section("Previous meetings");
                found = true;
                LinearLayout line = cardRow();
                addFixed(line, label(day, 15, MUTED, false), 116);
                addWeighted(line, centred(child(home, "team").optString("displayName"), 16, INK));
                addFixed(line, centred(left + " – " + right, 17, ACCENT), 84);
                addWeighted(line, centred(child(away, "team").optString("displayName"), 16, INK));
                addCard(content, line);
            }
        }
        return found;
    }

    private void timeline() {
        JSONArray events = array(details, "keyEvents");
        section("Match commentary");
        boolean hasEvents = false;
        for (int i = 0; i < events.length(); i++) {
            JSONObject event = events.optJSONObject(i);
            if (event == null) continue;
            String type = child(event, "type").optString("type");
            if ("start-delay".equals(type) || "end-delay".equals(type) || "kickoff".equals(type)) continue;
            String description = event.optString("text", event.optString("shortText"));
            if (description.isEmpty()) continue;
            String time = child(event, "clock").optString("displayValue");
            eventRow(event, type, time, description);
            hasEvents = true;
        }
        if (!hasEvents) note("Match events have not been published.");
    }

    private void lineups() {
        JSONArray rosters = array(details, "rosters");
        if (array(rosters.optJSONObject(0), "roster").length() == 0
                && array(rosters.optJSONObject(1), "roster").length() == 0) {
            note("pre".equals(selectedGame.state) ? "Lineups are not available yet." : "No lineups available for this match.");
            return;
        }
        LinearLayout sides = row();
        sides.setGravity(Gravity.TOP);
        addCard(content, sides);
        for (int i = 0; i < Math.min(2, rosters.length()); i++) {
            JSONObject team = rosters.optJSONObject(i);
            LinearLayout side = column();
            side.setPadding(dp(14), dp(10), dp(14), dp(10));
            side.setBackground(surface(SURFACE));
            LinearLayout.LayoutParams sideParams = new LinearLayout.LayoutParams(0, -2, 1);
            if (i == 1) sideParams.setMarginStart(dp(10));
            sides.addView(side, sideParams);
            String formation = MatchdayFeed.object(team, "formation");
            LinearLayout teamHeader = row();
            JSONObject club = child(team, "team");
            addWeighted(teamHeader, teamMark(club.optString("displayName"), club.optInt("id"), 18, 26));
            teamHeader.addView(label(formation, 16, ACCENT, true));
            teamHeader.setPadding(0,0,0,dp(7));
            side.addView(teamHeader);
            JSONArray players = array(team, "roster");
            PitchView pitch = PitchView.create(this, team);
            if (pitch != null) side.addView(pitch, new LinearLayout.LayoutParams(-1, dp(344)));
            if (players.length() == 0) side.addView(label("Line-up unavailable", 16, MUTED, false));
            for (boolean starter : new boolean[]{true, false}) {
                boolean heading = false;
                for (int j = 0; j < players.length(); j++) {
                    JSONObject player = players.optJSONObject(j);
                    if (player == null || player.optBoolean("starter") != starter) continue;
                    String name = child(player, "athlete").optString("displayName");
                    if (name.isEmpty()) continue;
                    if (!heading) {
                        side.addView(label(starter ? "Starting XI" : "Bench", 14, ACCENT, true));
                        heading = true;
                    }
                    LinearLayout playerRow = row();
                    playerRow.setMinimumHeight(dp(27));
                    addFixed(playerRow, label(player.optString("jersey"), 15, MUTED, true), 37);
                    addWeighted(playerRow, label(name, 16, INK, false));
                    side.addView(playerRow);
                }
            }
        }
    }

    private void stats() {
        JSONArray teams = array(child(details, "boxscore"), "teams");
        JSONObject home = null;
        JSONObject away = null;
        for (int i = 0; i < teams.length(); i++) {
            JSONObject team = teams.optJSONObject(i);
            int id = child(team, "team").optInt("id", -1);
            if (id == selectedGame.homeId) home = team;
            if (id == selectedGame.awayId) away = team;
        }
        JSONArray homeStats = array(home, "statistics");
        JSONArray awayStats = array(away, "statistics");
        if (homeStats.length() == 0 || awayStats.length() == 0) { note("Team stats are unavailable for this match."); return; }
        scoreRow(selectedGame.home, "pre".equals(selectedGame.state) ? "Season stats" : "Match stats", selectedGame.away);
        for (int i = 0; i < homeStats.length(); i++) {
            JSONObject stat = homeStats.optJSONObject(i);
            if (stat == null) continue;
            String left = stat.optString("displayValue", "—");
            String right = statValue(awayStats, stat.optString("name"));
            statRow(left, stat.optString("label", stat.optString("name")), right);
        }
    }

    private void showTable(String league) {
        cancelRequests();
        List<String> enabled = leagues();
        if (league != null) tableLeague = league;
        if (!enabled.contains(tableLeague)) tableLeague = enabled.isEmpty() ? null : enabled.get(0);
        standings = null;
        pending = tableLeague == null ? 0 : 1;
        header();
        renderTable();
        if (tableLeague == null) return;
        if (league != null) focusSidebar("table:" + league);
        final int token = generation;
        final String requested = tableLeague;
        requests.add(feed.submit(() -> {
            JSONArray result = null;
            try { result = MatchdayFeed.standings(requested); } catch (Exception ignored) {}
            JSONArray loaded = result;
            runOnUiThread(() -> {
                if (token != generation) return;
                standings = loaded;
                pending = 0;
                View focused = getCurrentFocus();
                Object tag = focused == null ? null : focused.getTag();
                renderTable();
                if (tag instanceof String) focusSidebar((String) tag);
            });
        }));
    }

    private void renderTable() {
        resetContent();
        resetSidebar("Competitions");
        SharedPreferences prefs = FootballConfig.preferences(this);
        String group = "";
        for (Map.Entry<String, String> entry : CompetitionMenu.sections(leagueNames.keySet()).entrySet()) {
            String slug = entry.getKey();
            if (!FootballConfig.isCompetitionEnabled(prefs, slug)) continue;
            if (!group.equals(entry.getValue())) {
                group = entry.getValue();
                groupLabel(group);
            }
            sidebarAction("table:" + slug, leagueName(slug), "", slug.equals(tableLeague),
                    () -> showTable(slug));
        }

        if (pending > 0) { note("Loading table…"); return; }
        if (standings == null || standings.length() == 0) {
            note(tableLeague == null ? "Choose competitions in Settings." : "No table available for this competition.");
            return;
        }
        int before = content.getChildCount();
        for (int i = 0; i < standings.length(); i++) drawGroup(standings.optJSONObject(i));
        if (content.getChildCount() == before) note("No table available for this competition.");
        if (standings.length() == 1 && array(child(standings.optJSONObject(0), "standings"), "entries").length() > 0) {
            // Keep the competition and column names visible when scrolling a single table.
            for (int i = 0; i < 2; i++) {
                View heading = content.getChildAt(before);
                content.removeView(heading);
                pinned.addView(heading);
            }
        }
        allowScrollFocus();
    }

    private void renderSettings() {
        resetContent();
        resetSidebar("Preferences");
        SharedPreferences prefs = FootballConfig.preferences(this);
        for (String group : new String[]{"Competitions", "My teams", "Background"}) {
            sidebarAction("settings:" + group, group, "", settingsGroup.equals(group), () -> {
                settingsGroup = group;
                renderSettings();
                focusSidebar("settings:" + group);
            });
        }
        if ("Background".equals(settingsGroup)) {
            heading("Stadium lights", "Turn off motion to keep the stadium still.");
            boolean motion = prefs.getBoolean("motion", true);
            preferenceRow("motion", "Moving lights", 0, motion, () -> {
                stadium.motion(!motion);
                savePreference("motion", !motion);
            });
            return;
        }
        if ("My teams".equals(settingsGroup)) {
            int selected = FootballConfig.enabledTeams(prefs).size();
            heading("Following " + selected + (selected == 1 ? " team" : " teams"),
                    "Find their fixtures and results in Favourites.");
            LinearLayout actions = row();
            TextView add = button(actions, "＋ Add a team", false, this::openTeamSearch);
            add.setLayoutParams(new LinearLayout.LayoutParams(-1, dp(43)));
            add.setGravity(Gravity.CENTER_VERTICAL);
            addCard(content, actions);
            for (FootballConfig.Team team : FootballConfig.teams(prefs)) {
                boolean enabled = FootballConfig.isTeamEnabled(prefs, team);
                String key = "team_" + team.key;
                preferenceRow(key, team.label(), team.espnId, enabled,
                        () -> toggleTeam(prefs, team, enabled, selected));
            }
            return;
        }
        List<FootballConfig.Competition> all = FootballConfig.competitions(prefs);
        int count = 0;
        for (FootballConfig.Competition league : all) {
            if (FootballConfig.isCompetitionEnabled(prefs, league)) count++;
        }
        final int selected = count;
        pinned.addView(label(selected + " of " + all.size() + " competitions enabled", 23, INK, true));
        TextView hint = label("Off competitions stay in the Matches list. Press OK there to turn one back on.", 15, MUTED, false);
        hint.setPadding(0, dp(4), 0, dp(12));
        pinned.addView(hint);
        LinearLayout pair = null;
        for (int i = 0; i < all.size(); i++) {
            FootballConfig.Competition league = all.get(i);
            if (i % 2 == 0) {
                pair = row();
                addCard(content, pair);
            }
            boolean enabled = FootballConfig.isCompetitionEnabled(prefs, league);
            String key = "competition_" + league.slug;
            LinearLayout tile = cardRow();
            tile.setMinimumHeight(dp(62));
            tile.setBackground(focusSurface(enabled ? 0xff16354e : 0xff101f32));
            tile.setTag(key);
            tile.setFocusable(true);
            tile.setOnClickListener(v -> togglePreference(key, enabled, selected, "Keep at least one competition."));
            LinearLayout names = column();
            names.addView(label(league.name, 16, enabled ? INK : MUTED, true));
            names.addView(label(league.region, 14, MUTED, false));
            addWeighted(tile, names);
            tile.addView(label(enabled ? "✓ On" : "Off", 15, enabled ? LIVE : MUTED, true));
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, -2, 1);
            params.setMarginEnd(dp(6));
            pair.addView(tile, params);
            if (i % 2 == 0 && i == all.size()-1) addWeighted(pair, new View(this));
        }
    }

    private void openTeamSearch() {
        cancelRequests();
        searchReturn = page;
        page = Page.SEARCH;
        teamResults.clear();
        header();
        resetContent();
        heading("Add a team", "Search for a club or national team.");
        LinearLayout search = row();
        teamQuery = new EditText(this);
        teamQuery.setSingleLine(true);
        teamQuery.setTextColor(INK);
        teamQuery.setHintTextColor(MUTED);
        teamQuery.setTextSize(20);
        teamQuery.setHint("Team name");
        teamQuery.setPadding(dp(15), dp(10), dp(15), dp(10));
        teamQuery.setBackground(focusSurface(SURFACE));
        teamQuery.setInputType(android.text.InputType.TYPE_CLASS_TEXT);
        teamQuery.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(64)});
        teamQuery.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        teamQuery.setOnEditorActionListener((view, action, event) -> {
            boolean enter = event != null && event.getKeyCode() == android.view.KeyEvent.KEYCODE_ENTER
                    && event.getAction() == android.view.KeyEvent.ACTION_DOWN;
            if (action != EditorInfo.IME_ACTION_SEARCH && !enter) return false;
            searchTeams();
            return true;
        });
        addWeighted(search, teamQuery);
        TextView submit = button(search, "Search", false, this::searchTeams);
        teamQuery.setId(View.generateViewId());
        submit.setId(View.generateViewId());
        teamQuery.setNextFocusRightId(submit.getId());
        submit.setNextFocusLeftId(teamQuery.getId());
        addCard(content, search);
        searchResultsPanel = column();
        content.addView(searchResultsPanel);
        teamQuery.requestFocus();
    }

    private void searchTeams() {
        String query = teamQuery.getText().toString().trim();
        hideKeyboard();
        cancelRequests();
        teamResults.clear();
        if (query.length() < 2) {
            searchMessage("Enter at least two characters.");
            return;
        }
        pending = 1;
        searchMessage("Searching teams…");
        int token = generation;
        requests.add(feed.submit(() -> {
            List<FootballConfig.Team> results = null;
            try { results = MatchdayFeed.searchTeams(query); } catch (Exception ignored) {}
            List<FootballConfig.Team> loaded = results;
            runOnUiThread(() -> {
                if (token != generation) return;
                pending = 0;
                if (!FootballConfig.sameTeamSearch(query, teamQuery.getText())) {
                    searchMessage("Press Search for the edited team name.");
                    return;
                }
                if (loaded == null) {
                    searchMessage("Search is unavailable. Try again.");
                    return;
                }
                teamResults = loaded;
                renderTeamResults();
                View focused = getCurrentFocus();
                if (!teamResults.isEmpty() && (focused == teamQuery
                        || (focused != null && "Search".equals(focused.getTag())))) {
                    focusResult(teamResults.get(0).espnId);
                }
            });
        }));
    }

    private void searchMessage(String message) {
        searchResultsPanel.removeAllViews();
        TextView text = label(message, 16, MUTED, false);
        text.setPadding(0, dp(9), 0, dp(9));
        searchResultsPanel.addView(text);
    }

    private void renderTeamResults() {
        searchResultsPanel.removeAllViews();
        if (teamResults.isEmpty()) {
            searchMessage("No football teams found. Try a different name.");
            return;
        }
        SharedPreferences prefs = FootballConfig.preferences(this);
        for (FootballConfig.Team team : teamResults) {
            FootballConfig.Team saved = FootballConfig.findTeam(prefs, team.espnId);
            boolean following = saved != null && FootballConfig.isTeamEnabled(prefs, saved);
            LinearLayout item = cardRow();
            item.setTag("result:" + team.espnId);
            item.setOnFocusChangeListener((v, focused) -> { if (focused) lightTeams(team.espnId, 0); });
            item.setMinimumHeight(dp(54));
            item.setFocusable(true);
            item.setBackground(focusSurface(SURFACE));
            item.setContentDescription(team.label() + (following ? ", following" : ", follow"));
            item.setOnClickListener(view -> {
                if (following) {
                    if (FootballConfig.enabledTeams(prefs).size() <= 1) {
                        android.widget.Toast.makeText(this, "Keep at least one favourite team.",
                                android.widget.Toast.LENGTH_SHORT).show();
                        return;
                    }
                    FootballConfig.unfollow(prefs, saved);
                } else FootballConfig.follow(prefs, team);
                renderTeamResults();
                focusResult(team.espnId);
            });
            addWeighted(item, teamMark(team.label(), team.espnId, 18, 29));
            addFixed(item, label(team.subtitle, 14, MUTED, false), 240);
            addFixed(item, centred(following ? "✓  Following" : "＋ Follow", 16, ACCENT), 130);
            addCard(searchResultsPanel, item);
        }
    }

    private void focusResult(int id) {
        View result = searchResultsPanel.findViewWithTag("result:" + id);
        if (result != null) result.requestFocus();
    }

    private void hideKeyboard() {
        if (teamQuery == null) return;
        getSystemService(InputMethodManager.class).hideSoftInputFromWindow(teamQuery.getWindowToken(), 0);
    }

    private void preferenceRow(String key, String title, int crest, boolean enabled, Runnable change) {
        LinearLayout item = cardRow();
        item.setTag(key);
        item.setBackground(focusSurface(SURFACE));
        item.setMinimumHeight(dp(53));
        item.setFocusable(true);
        item.setContentDescription(title + (enabled ? ", on" : ", off"));
        item.setOnClickListener(view -> change.run());
        if (crest > 0) addWeighted(item, teamMark(title, crest, 19, 28));
        else addWeighted(item, label(title, 18, INK, true));
        TextView value = centred(enabled ? "✓  On" : "Off", 15, enabled ? ACCENT : MUTED);
        value.setPadding(dp(7), dp(5), dp(7), dp(5));
        value.setBackground(surface(enabled ? SELECTED : 0x40101827));
        addFixed(item, value, 78);
        addCard(content, item);
    }

    private void togglePreference(String key, boolean enabled, int selected, String warning) {
        if (enabled && selected <= 1) {
            android.widget.Toast.makeText(this, warning, android.widget.Toast.LENGTH_SHORT).show();
            return;
        }
        savePreference(key, !enabled);
    }

    private void savePreference(String key, boolean value) {
        FootballConfig.preferences(this).edit().putBoolean(key, value).apply();
        renderSettings();
        View item = content.findViewWithTag(key);
        if (item != null) item.requestFocus();
    }

    private void toggleTeam(SharedPreferences prefs, FootballConfig.Team team, boolean enabled, int selected) {
        if (enabled && selected <= 1) {
            android.widget.Toast.makeText(this, "Keep at least one favourite team.",
                    android.widget.Toast.LENGTH_SHORT).show();
            return;
        }
        if (enabled) FootballConfig.unfollow(prefs, team);
        else FootballConfig.follow(prefs, team);
        renderSettings();
        View item = content.findViewWithTag("team_" + team.key);
        if (item == null) item = content.findViewWithTag("＋ Add a team");
        if (item != null) item.requestFocus();
    }

    private void resetSidebar(String title) {
        sidebar.removeAllViews();
        sidebarScroll.scrollTo(0, 0);
        TextView heading = label(title, 16, MUTED, true);
        heading.setPadding(dp(12), dp(6), 0, dp(10));
        sidebar.addView(heading);
    }

    private void sidebarAction(String tag, String title, String value, boolean selected, Runnable action) {
        LinearLayout item = row();
        item.setTag(tag);
        item.setPadding(dp(12), dp(5), dp(12), dp(5));
        item.setMinimumHeight(dp(45));
        item.setBackground(focusSurface(selected ? SELECTED : Color.TRANSPARENT));
        lift(item);
        boolean club = tag.matches("team:[0-9]+");
        int badgeId = club ? Integer.parseInt(tag.substring(5)) : 0;
        if (club) {
            LinearLayout.LayoutParams crest = new LinearLayout.LayoutParams(dp(29), dp(29));
            crest.setMarginEnd(dp(9));
            item.addView(crestView(title, badgeId), crest);
        }
        item.setOnFocusChangeListener((v, focused) -> {
            if (focused && club) lightTeams(badgeId, 0);
            else if (focused && page == Page.FAVOURITES) lightTeams(teamFilter, 0);
            else if (focused && page != Page.MATCHES) lightTeams(0, 0);
        });
        item.setFocusable(true);
        item.setOnClickListener(view -> action.run());
        if ((tag.startsWith("league:") && !tag.equals("league:null"))
                || tag.startsWith("star:") || tag.startsWith("table:")) {
            String slug = tag.substring(tag.indexOf(':') + 1);
            LinearLayout.LayoutParams badge = new LinearLayout.LayoutParams(dp(29), dp(29));
            badge.setMarginEnd(dp(9));
            item.addView(crestView(title, CompetitionMenu.badge(slug)), badge);
            item.setContentDescription(title + ("Off".equals(value) ? ", off, press OK to enable"
                    : value.isEmpty() ? "" : ", " + value + " matches"));
        }
        addWeighted(item, label(title, 16, selected ? ACCENT : INK, true));
        if (!value.isEmpty()) item.addView(label(value, 14, MUTED, false));
        addCard(sidebar, item);
    }

    private void focusSidebar(String tag) {
        View item = sidebar.findViewWithTag(tag);
        if (item != null) item.requestFocus();
    }

    private void heading(String title, String subtitle) {
        TextView heading = label(title, 28, INK, true);
        heading.setPadding(0, dp(3), 0, dp(3));
        content.addView(heading);
        if (!subtitle.isEmpty()) note(subtitle);
    }

    private void contentAction(String title, Runnable action) {
        LinearLayout actions = row();
        content.addView(actions);
        button(actions, title, false, action);
    }

    private void drawGroup(JSONObject group) {
        JSONArray entries = array(child(group, "standings"), "entries");
        if (entries.length() == 0) {
            JSONArray children = array(group, "children");
            for (int i = 0; i < children.length(); i++) drawGroup(children.optJSONObject(i));
            return;
        }
        section(group.optString("name", FootballConfig.competitionName(tableLeague)));
        tableRow("#", "Club", 0, new String[]{"Played", "Won", "Drawn", "Lost", "GD", "Pts"}, true);
        for (int j = 0; j < entries.length(); j++) {
            JSONObject entry = entries.optJSONObject(j);
            if (entry == null) continue;
            JSONArray values = array(entry, "stats");
            JSONObject team = child(entry, "team");
            String name = team.optString("displayName");
            if (name.isEmpty()) continue;
            LinearLayout teamRow = tableRow(statValue(values, "rank"), name, team.optInt("id"),
                    new String[]{statValue(values, "gamesPlayed"), statValue(values, "wins"),
                            statValue(values, "ties"), statValue(values, "losses"),
                            statValue(values, "pointDifferential"), statValue(values, "points")}, false);
            teamRow.setOnFocusChangeListener((v, focused) -> {
                if (focused) lightTeams(team.optInt("id"), 0);
                v.setBackground(focused ? plate(0xff316697, 0xff173b62, 0xffbbeaff) : surface(SURFACE));
            });
            teamRow.setOnClickListener(v -> showRecord(name, values));
        }
    }

    private static String statValue(JSONArray values, String key) {
        for (int i = 0; i < values.length(); i++) {
            JSONObject value = values.optJSONObject(i);
            if (value != null && key.equals(value.optString("name"))) return value.optString("displayValue", "—");
        }
        return "—";
    }

    private void showRecord(String name, JSONArray values) {
        LinearLayout stats = column();
        stats.setPadding(dp(24), dp(6), dp(24), dp(6));
        String[][] fields = {{"Position", "rank"}, {"Points", "points"}, {"Played", "gamesPlayed"},
                {"Won", "wins"}, {"Drawn", "ties"}, {"Lost", "losses"}, {"Goals scored", "pointsFor"},
                {"Goals conceded", "pointsAgainst"}, {"Goal difference", "pointDifferential"}};
        for (String[] field : fields) {
            String value = statValue(values, field[1]);
            if (value.isEmpty() || value.equals("—")) continue;
            LinearLayout line = row();
            line.setMinimumHeight(dp(31));
            addWeighted(line, label(field[0], 16, MUTED, false));
            line.addView(label(value, 17, INK, true));
            stats.addView(line);
        }
        new android.app.AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle(name).setView(stats).setPositiveButton(android.R.string.ok, null).show();
    }

    private LinearLayout tableRow(String position, String name, int id, String[] stats, boolean header) {
        LinearLayout line = row();
        boolean favourite = favourites.contains(id);
        line.setMinimumHeight(dp(header ? 34 : 40));
        int shade = header ? 0xff0a1a2c : favourite ? SELECTED
                : content.getChildCount() % 2 == 0 ? 0xff142b43 : 0xff11253a;
        line.setBackgroundColor(shade);
        if (!header) {
            line.setFocusable(true);
            line.setOnFocusChangeListener((v, focused) -> v.setBackgroundColor(focused ? 0xff195987 : shade));
        }
        addFixed(line, centred(position, 15, favourite ? ACCENT : MUTED), 39);
        if (header) addWeighted(line, label(name, 15, MUTED, true));
        else addWeighted(line, teamMark(name, id, 16, 24));
        for (int i = 0; i < stats.length; i++) {
            addFixed(line, centred(stats[i], header ? 14 : 16,
                    i == stats.length - 1 ? ACCENT : header ? MUTED : INK), 55);
        }
        content.addView(line);
        return line;
    }

    private void scoreRow(String left, String title, String right) {
        LinearLayout row = cardRow();
        fillScoreRow(row, left, title, right);
        addCard(content, row);
    }

    private void fillScoreRow(LinearLayout row, String left, String title, String right) {
        addWeighted(row, centred(left, 17, INK));
        addWeighted(row, centred(title, 16, MUTED));
        addWeighted(row, centred(right, 17, INK));
    }

    private void statRow(String left, String title, String right) {
        LinearLayout card = column();
        card.setPadding(dp(14), dp(6), dp(14), dp(9));
        card.setBackground(surface(SURFACE));
        LinearLayout values = row();
        fillScoreRow(values, left, title, right);
        card.addView(values);
        float home = numericStat(left);
        float away = numericStat(right);
        if (home >= 0 && away >= 0 && home + away > 0) {
            LinearLayout bar = row();
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, dp(4));
            params.setMargins(dp(30), dp(5), dp(30), 0);
            card.addView(bar, params);
            if (home > 0) addStatBar(bar, home, ACCENT);
            if (away > 0) addStatBar(bar, away, 0xffb6b0ee);
        }
        addCard(content, card);
    }

    private void addStatBar(LinearLayout bar, float value, int colour) {
        View segment = new View(this);
        segment.setBackground(surface(colour));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, -1, value);
        params.setMargins(dp(2), 0, dp(2), 0);
        bar.addView(segment, params);
    }

    private static float numericStat(String value) {
        try {
            float number = Float.parseFloat(value.replace("%", "").trim());
            return Float.isFinite(number) ? number : -1;
        } catch (NumberFormatException ignored) {
            return -1;
        }
    }

    private void eventRow(JSONObject event, String type, String time, String description) {
        LinearLayout line = cardRow();
        line.setFocusable(true);
        line.setTag("event:" + event.optString("id", time + description));
        line.setMinimumHeight(dp(43));
        line.setBackground(matchRowSurface());
        addFixed(line, label(time, 15, ACCENT, true), 66);
        String team = child(event, "team").optString("displayName");
        String kind = "";
        int tone = MUTED;
        switch (type) {
            case "goal": kind = "Goal"; tone = LIVE; break;
            case "yellow-card": kind = "Yellow card"; tone = 0xffffd66b; break;
            case "red-card": kind = "Red card"; tone = 0xffffa7a5; break;
            case "substitution": kind = "Substitution"; break;
        }
        LinearLayout story = column();
        if (!kind.isEmpty()) {
            story.addView(label(kind + (team.isEmpty() ? "" : "   ·   " + team), 15, tone, true));
        }
        story.addView(label(description, 16, INK, false));
        addWeighted(line, story);
        addCard(content, line);
    }

    private int homeBadge, awayBadge;

    private void lightTeams(int home, int away) {
        homeBadge = home;
        awayBadge = away;
        paintTeams();
        clock.removeCallbacks(requestArtwork);
        if (home > 0 || away > 0) clock.postDelayed(requestArtwork, 160);
    }

    private Bitmap fullBadge(int id) {
        Bitmap full = artwork.get(id);
        return full == null ? crests.get(id) : full;
    }

    private void paintTeams() {
        stadium.teams(fullBadge(homeBadge), fullBadge(awayBadge));
        if (teamBanner != null) teamBanner.setColors(new int[]{
                stadium.tint(true), 0xff0e1e34, stadium.tint(false)});
    }

    private void requestLargeBadge(int id) {
        if (images.isShutdown() || id <= 0 || artwork.get(id) != null || crestRequests.containsKey(id)
                || android.os.SystemClock.elapsedRealtime() < crestRetry.getOrDefault(id, 0L)
                || !artworkPending.add(id)) return;
        images.execute(() -> {
            Bitmap badge = TeamCrests.load(id);
            runOnUiThread(() -> {
                artworkPending.remove(id);
                if (badge == null || isDestroyed()) return;
                artwork.put(id, badge);
                if (homeBadge == id || awayBadge == id) paintTeams();
            });
        });
    }

    private void lift(View view) {
        android.animation.StateListAnimator states = new android.animation.StateListAnimator();
        states.addState(new int[]{android.R.attr.state_focused},
                android.animation.ObjectAnimator.ofFloat(view, "translationZ", dp(6)).setDuration(125));
        states.addState(new int[]{}, android.animation.ObjectAnimator.ofFloat(view, "translationZ", 0).setDuration(150));
        view.setStateListAnimator(states);
    }

    private void resetContent() {
        teamBanner = null;
        if (page == Page.DETAILS && selectedGame != null) lightTeams(selectedGame.homeId, selectedGame.awayId);
        else lightTeams(page == Page.FAVOURITES ? teamFilter : 0, 0);
        if (nextRequest != null) nextRequest.cancel(true);
        scroll.setFocusable(false);
        scroll.setBackground(null);
        scroll.setOnFocusChangeListener(null);
        pinned.removeAllViews();
        content.removeAllViews();
        scroll.scrollTo(0, 0);
    }

    private void allowScrollFocus() {
        scroll.setFocusable(true);
        scroll.setOnFocusChangeListener((v, focused) -> v.setBackgroundColor(focused ? 0x141984c7 : Color.TRANSPARENT));
    }

    private LinearLayout cardRow() {
        LinearLayout row = row();
        row.setPadding(dp(14), dp(6), dp(14), dp(6));
        row.setBackground(surface(SURFACE));
        return row;
    }

    private void section(String title) {
        TextView text = label(title, 18, ACCENT, true);
        text.setPadding(0, dp(10), 0, dp(6));
        content.addView(text);
    }

    private void note(String message) {
        TextView text = label(message, 16, MUTED, false);
        text.setPadding(0, dp(8), 0, dp(8));
        content.addView(text);
    }

    private TextView button(LinearLayout parent, String title, boolean active, Runnable action) {
        TextView button = centred(title, 15, active ? ACCENT : INK);
        button.setTag(title);
        button.setFocusable(true);
        button.setPadding(dp(11), dp(4), dp(11), dp(4));
        button.setMinHeight(dp(41));
        button.setElevation(dp(2));
        button.setMinWidth(dp(40));
        button.setBackground(focusSurface(active ? SELECTED : 0x99132640));
        lift(button);
        button.setOnClickListener(view -> {
            action.run();
            View replacement = controls.findViewWithTag(title);
            if (replacement != null) replacement.requestFocus();
        });
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-2, -2);
        params.setMargins(0, dp(5), dp(8), dp(4));
        parent.addView(button, params);
        return button;
    }

    private void addCard(LinearLayout parent, View view) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.bottomMargin = dp(5);
        parent.addView(view, params);
    }

    private void addFixed(LinearLayout parent, TextView view, int width) {
        parent.addView(view, new LinearLayout.LayoutParams(dp(width), -2));
    }

    private void addWeighted(LinearLayout parent, View view) {
        parent.addView(view, new LinearLayout.LayoutParams(0, -2, 1));
    }

    private LinearLayout teamMark(String name, int id, int textSize, int iconSize) {
        LinearLayout team = row();
        team.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(dp(iconSize), dp(iconSize));
        params.setMargins(dp(8), 0, dp(8), 0);
        team.addView(crestView(name, id), params);
        team.addView(label(name, textSize, INK, true), new LinearLayout.LayoutParams(0, -2, 1));
        return team;
    }

    private LinearLayout featuredTeam(String name, int id) {
        LinearLayout team = row();
        team.setPadding(dp(6), 0, dp(6), 0);
        boolean home = id == selectedGame.homeId;
        View mark = crestView(name, id, true);
        LinearLayout.LayoutParams logo = new LinearLayout.LayoutParams(dp(104), dp(104));
        if (home) team.addView(mark, logo);
        TextView title = centred(name, 21, INK);
        title.setPadding(dp(8), 0, dp(8), 0);
        title.setGravity(home ? Gravity.START : Gravity.END);
        addWeighted(team, title);
        if (!home) team.addView(mark, logo);
        return team;
    }

    private View crestView(String name, int id) {
        return crestView(name, id, false);
    }

    private View crestView(String name, int id, boolean large) {
        android.widget.FrameLayout holder = new android.widget.FrameLayout(this);
        holder.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        String initials = name.trim().isEmpty() ? "" : name.trim().substring(0, 1).toUpperCase(Locale.ROOT);
        TextView fallback = centred(initials, 14, INK);
        GradientDrawable badge = surface(SELECTED);
        badge.setShape(GradientDrawable.OVAL);
        fallback.setBackground(badge);
        holder.addView(fallback, new android.widget.FrameLayout.LayoutParams(-1, -1));
        ImageView crest = new ImageView(this);
        crest.setScaleType(ImageView.ScaleType.FIT_CENTER);
        crest.setPadding(dp(3), dp(3), dp(3), dp(3));
        holder.addView(crest, new android.widget.FrameLayout.LayoutParams(-1, -1));
        crest.setTag(large);
        if (large) crest.setPadding(dp(6), dp(6), dp(6), dp(6));
        loadCrest(id, crest);
        return holder;
    }

    private void loadCrest(int id, ImageView target) {
        if (id == 0 || android.os.SystemClock.elapsedRealtime() < crestRetry.getOrDefault(id, 0L)) return;
        Bitmap cached = Boolean.TRUE.equals(target.getTag()) ? artwork.get(id) : crests.get(id);
        if (cached != null) {
            displayCrest(target, cached, id);
            return;
        }
        List<WeakReference<ImageView>> waiting = crestRequests.get(id);
        if (waiting != null) {
            waiting.add(new WeakReference<>(target));
            return;
        }
        waiting = new ArrayList<>();
        waiting.add(new WeakReference<>(target));
        crestRequests.put(id, waiting);
        images.execute(() -> {
            Bitmap full = TeamCrests.load(id);
            int size = full == null ? 0 : Math.max(full.getWidth(), full.getHeight());
            Bitmap loaded = size <= 100 ? full : Bitmap.createScaledBitmap(full,
                    Math.max(1, full.getWidth()*100/size), Math.max(1, full.getHeight()*100/size), true);
            runOnUiThread(() -> {
                List<WeakReference<ImageView>> targets = crestRequests.remove(id);
                if (loaded == null) {
                    crestRetry.put(id, android.os.SystemClock.elapsedRealtime() + 12000);
                    return;
                }
                crestRetry.remove(id);
                if (id > 0) artwork.put(id, full);
                crests.put(id, loaded);
                if (homeBadge == id || awayBadge == id) paintTeams();
                for (WeakReference<ImageView> reference : targets) {
                    ImageView view = reference.get();
                    if (view != null) displayCrest(view, Boolean.TRUE.equals(view.getTag()) ? full : loaded, id);
                }
            });
        });
    }

    private void displayCrest(ImageView view, Bitmap crest, int id) {
        GradientDrawable badge = surface(id == -1 ? SELECTED : 0xffe3eef9);
        badge.setShape(GradientDrawable.OVAL);
        view.setBackground(badge);
        view.setImageBitmap(crest);
    }

    private LinearLayout column() {
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        return layout;
    }

    private LinearLayout row() {
        LinearLayout layout = new LinearLayout(this);
        layout.setGravity(Gravity.CENTER_VERTICAL);
        return layout;
    }

    private TextView label(String value, int size, int colour, boolean bold) {
        TextView text = new TextView(this);
        text.setText(value);
        text.setTextSize(size);
        text.setTextColor(colour);
        text.setShadowLayer(dp(3), 0, dp(1), 0x99000917);
        if (size >= 21) text.setLetterSpacing(-0.022f);
        if (bold) text.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        return text;
    }

    private TextView centred(String value, int size, int colour) {
        TextView text = label(value, size, colour, true);
        text.setGravity(Gravity.CENTER);
        return text;
    }

    private GradientDrawable surface(int colour) {
        GradientDrawable background = new GradientDrawable();
        background.setColor(colour);
        background.setCornerRadius(dp(6));
        return background;
    }

    private GradientDrawable plate(int top, int base, int rim) {
        GradientDrawable shape = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{top, base});
        shape.setCornerRadius(dp(9));
        shape.setStroke(Color.alpha(rim) > 180 ? dp(2) : 1, rim);
        return shape;
    }

    private StateListDrawable focusSurface(int colour) {
        StateListDrawable states = new StateListDrawable();
        states.addState(new int[]{android.R.attr.state_pressed}, plate(0xff286998, 0xff10263e, INK));
        states.addState(new int[]{android.R.attr.state_focused}, plate(0xff387ab0, 0xff12365e, 0xffe6faff));
        states.addState(new int[]{}, colour == SELECTED ? plate(0xff154772, 0xff0c2e50, 0x958bdcff)
                : colour == Color.TRANSPARENT ? surface(colour) : plate(0xf121344b, colour, 0x797091ac));
        return states;
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
