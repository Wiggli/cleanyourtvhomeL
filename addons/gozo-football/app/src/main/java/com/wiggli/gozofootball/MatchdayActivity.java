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
    private static final int ACCENT = 0xff7af0c6;
    private static final int LIVE = 0xff82e6ad;
    private static final int SURFACE = 0xff182229;
    private static final int SELECTED = 0xff153b35;
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("EEE, d MMM", Locale.ENGLISH);
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm", Locale.ENGLISH);
    private static final DateTimeFormatter MATCH_DATE =
            DateTimeFormatter.ofPattern("EEE, d MMM 'at' HH:mm", Locale.ENGLISH);
    private enum Page { MATCHES, FAVOURITES, TABLES, SETTINGS, DETAILS, SEARCH }

    private final ExecutorService feed = Executors.newFixedThreadPool(5);
    private final ExecutorService images = Executors.newFixedThreadPool(3);
    private final LruCache<Integer, Bitmap> crests = new LruCache<>(64);
    private final Map<Integer, List<WeakReference<ImageView>>> crestRequests = new HashMap<>();
    private final Set<Integer> unavailableCrests = new HashSet<>();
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
    private final Map<String, String> leagueNames = new HashMap<>();
    private LinearLayout controls, content, sidebar;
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
    private String detailTab = "Timeline";
    private String competitionFilter;
    private int teamFilter;
    private boolean upcoming = true;
    private boolean teamSettings = true;
    private int generation, pending;
    private final ScoreboardLoadStatus listStatus = new ScoreboardLoadStatus();

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN
                | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
        date = LocalDate.now();
        LinearLayout root = column();
        root.setBackground(new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{0xff10191f, 0xff0b1117, 0xff090e13}));
        root.setPadding(dp(34), dp(18), dp(34), dp(20));
        controls = column();
        root.addView(controls);
        LinearLayout body = row();
        body.setGravity(Gravity.TOP);
        root.addView(body, new LinearLayout.LayoutParams(-1, 0, 1));
        sidebarScroll = new ScrollView(this);
        sidebarScroll.setFocusable(false);
        sidebar = column();
        sidebarScroll.addView(sidebar);
        LinearLayout.LayoutParams sideParams = new LinearLayout.LayoutParams(dp(192), -1);
        sideParams.setMarginEnd(dp(20));
        body.addView(sidebarScroll, sideParams);
        scroll = new ScrollView(this);
        scroll.setFocusable(false);
        scroll.setFillViewport(false);
        content = column();
        scroll.addView(content);
        body.addView(scroll, new LinearLayout.LayoutParams(0, -1, 1));
        setContentView(root);
        showDay();
    }

    @Override protected void onResume() {
        super.onResume();
        clock.postDelayed(liveTick, 60_000);
    }

    @Override protected void onPause() {
        clock.removeCallbacks(liveTick);
        super.onPause();
    }

    @Override protected void onDestroy() {
        cancelRequests();
        feed.shutdownNow();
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
            listStatus.clearList();
            games.clear();
            competitionFilter = null;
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
                    if (loaded != null) games.put(league, loaded);
                    else listStatus.requestFailed();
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

    private void header() {
        controls.removeAllViews();
        LinearLayout tabs = row();
        tabs.setPadding(0, 0, 0, dp(page == Page.MATCHES ? 4 : 9));
        controls.addView(tabs);
        LinearLayout masthead = column();
        TextView title = label(page == Page.MATCHES ? "Matchday" : "Football", 32, INK, true);
        masthead.addView(title);
        tabs.addView(masthead, new LinearLayout.LayoutParams(0, -2, 1));
        sidebarScroll.setVisibility(page == Page.DETAILS || page == Page.SEARCH ? View.GONE : View.VISIBLE);
        if (page == Page.SEARCH) {
            button(tabs, "‹ Back", false, this::onBackPressed);
            return;
        }
        if (page == Page.DETAILS) {
            button(tabs, "‹ Back", false, this::onBackPressed);
            for (String tab : new String[]{"Timeline", "Lineups", "Stats"}) {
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
            calendar.setText(DAY.format(date) + "  ▾");
            calendar.setContentDescription("Choose date, " + MatchdayHeader.date(date, LocalDate.now()));
            button(days, "›", false, () -> selectDay(date.plusDays(1))).setContentDescription("Next day");
            button(days, "Today", date.equals(LocalDate.now()), () -> selectDay(LocalDate.now()));
            days.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1));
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

    private void competition(String key, String title, int count) {
        String tag = "league:" + key;
        sidebarAction(tag, title, Integer.toString(count), java.util.Objects.equals(key, competitionFilter), () -> {
            competitionFilter = key;
            renderDay();
            focusSidebar(tag);
        });
    }

    private void changePage(Page next) {
        if (page == next) return;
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
        resetSidebar("Competitions");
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
            if (!entry.getValue().isEmpty() || entry.getKey().equals(competitionFilter)) {
                counts.put(entry.getKey(), count);
            }
        }
        for (MatchFilter choice : MatchFilter.values()) {
            TextView tab = controls.findViewWithTag(choice.label);
            tab.setText(choice.label + "  " + totals[choice.ordinal()]);
        }
        competition(null, "All leagues", total);
        for (Map.Entry<String, Integer> entry : counts.entrySet()) {
            competition(entry.getKey(), leagueName(entry.getKey()), entry.getValue());
        }
        int failures = listStatus.displayedFailures();
        if (failures > 0) {
            note(visible.isEmpty() ? "Some scores are unavailable." : "Some scores may be out of date.");
            contentAction("Try again", this::showDay);
        }
        visible.sort(Comparator.comparingInt((MatchdayFeed.Game g) -> "in".equals(g.state) ? 0
                : isFavourite(g) ? 1 : "pre".equals(g.state) ? 2 : 3).thenComparingLong(g -> g.time));
        if (visible.isEmpty() && failures == 0) {
            heading(filter == MatchFilter.LIVE ? "No live matches" : "No matches here", "");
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
        matchdaySection(competitionFilter == null ? MatchdayHeader.date(date, LocalDate.now()) : leagueName(competitionFilter));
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
        resetSidebar("Teams");
        sidebarAction("team:all", "All favourites", "", teamFilter == 0, () -> filterTeam(0, "team:all"));
        for (FootballConfig.Team team : FootballConfig.teams(FootballConfig.preferences(this))) {
            if (!favourites.contains(team.espnId)) continue;
            String tag = "team:" + team.espnId;
            sidebarAction(tag, team.label(), "", teamFilter == team.espnId,
                    () -> filterTeam(team.espnId, tag));
        }
        sidebarAction("team:add", "＋ Add a team", "", false, this::openTeamSearch);
        FootballConfig.Team team = FootballConfig.findTeam(FootballConfig.preferences(this), teamFilter);
        String mode = upcoming ? "Upcoming fixtures" : "Recent results";
        heading(team == null ? mode : team.label(), team == null ? "All favourites" : mode);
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
            scheduleRow(game);
        }
        if (ordered.isEmpty()) note(SchedulePresentation.empty(upcoming, partialFailure));
    }

    private void filterTeam(int team, String tag) {
        teamFilter = team;
        renderSchedule();
        focusSidebar(tag);
    }

    private void scheduleRow(MatchdayFeed.Game game) {
        LinearLayout match = row();
        match.setTag(game.id);
        match.setPadding(dp(14), dp(6), dp(14), dp(6));
        match.setMinimumHeight(dp(68));
        match.setBackground(matchRowSurface());
        match.setFocusable(true);
        match.setOnClickListener(view -> openGame(game));

        boolean live = "in".equals(game.state);
        String time = kickoff(game);
        String phase = MatchRowText.phase(game.state, game.status, time);
        String scoreDescription = !"pre".equals(game.state) && !game.homeScore.isEmpty() && !game.awayScore.isEmpty()
                ? ", score " + game.homeScore + " to " + game.awayScore : "";
        match.setContentDescription(leagueName(game) + ", " + game.home + " vs " + game.away + ", "
                + (phase.equals(time) ? "kickoff " + time : phase) + scoreDescription);

        LinearLayout timing = column();
        TextView state = label(phase, 16, live ? LIVE : INK, true);
        state.setMaxLines(2);
        state.setEllipsize(android.text.TextUtils.TruncateAt.END);
        timing.addView(state);
        TextView league = label(leagueName(game), 13, MUTED, false);
        league.setMaxLines(2);
        league.setEllipsize(android.text.TextUtils.TruncateAt.END);
        timing.addView(league);
        LinearLayout.LayoutParams timeWidth = new LinearLayout.LayoutParams(dp(112), -2);
        timeWidth.setMarginEnd(dp(12));
        match.addView(timing, timeWidth);

        LinearLayout teams = column();
        addWeighted(match, teams);
        scoreTeam(teams, game.home, game.homeId, MatchRowText.score(game.state, game.homeScore), live);
        scoreTeam(teams, game.away, game.awayId, MatchRowText.score(game.state, game.awayScore), live);

        LinearLayout.LayoutParams rowParams = new LinearLayout.LayoutParams(-1, -2);
        rowParams.bottomMargin = dp(4);
        content.addView(match, rowParams);
    }

    private void matchdaySection(String title) {
        TextView heading = label(title, 17, ACCENT, true);
        heading.setPadding(dp(3), dp(6), 0, dp(4));
        content.addView(heading);
    }

    private void matchdayFixture(MatchdayFeed.Game game, boolean favourite) {
        LinearLayout fixture = row();
        fixture.setTag(game.id);
        fixture.setTag(R.id.matchday_fixture, Boolean.TRUE);
        fixture.setPadding(dp(16), dp(6), dp(16), dp(6));
        fixture.setMinimumHeight(dp(68));
        fixture.setBackground(matchRowSurface());
        fixture.setFocusable(true);
        fixture.setOnClickListener(view -> openGame(game));

        String kickoff = kickoff(game);
        String phase = MatchRowText.phase(game.state, game.status, kickoff);
        boolean live = "in".equals(game.state);
        String main = MatchdayHeader.fixtureMain(game.state, kickoff, phase, game.homeScore, game.awayScore);
        String statusText = MatchdayHeader.fixtureStatus(game.state, kickoff, phase, main);
        String league = leagueName(game);
        String leagueText = MatchdayHeader.fixtureLeague(league, competitionFilter != null, favourite);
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
        if (!statusText.isEmpty()) {
            TextView status = centred(statusText, 13, live ? LIVE : INK);
            status.setIncludeFontPadding(false);
            status.setMaxLines(2);
            status.setEllipsize(android.text.TextUtils.TruncateAt.END);
            middle.addView(status);
        }
        if (!leagueText.isEmpty()) {
            TextView caption = centred(leagueText, 12, favourite ? ACCENT : MUTED);
            caption.setIncludeFontPadding(false);
            caption.setSingleLine(true);
            caption.setEllipsize(android.text.TextUtils.TruncateAt.END);
            caption.setMaxWidth(dp(126));
            middle.addView(caption);
        }
        fixture.addView(middle, new LinearLayout.LayoutParams(dp(136), -2));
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
        GradientDrawable normal = surface(0xff162128);
        normal.setCornerRadius(dp(7));
        GradientDrawable focused = surface(0xff204c42);
        focused.setCornerRadius(dp(7));
        focused.setStroke(dp(2), 0xff9effd9);
        StateListDrawable states = new StateListDrawable();
        states.addState(new int[]{android.R.attr.state_focused}, focused);
        states.addState(new int[]{}, normal);
        return states;
    }

    private void scoreTeam(LinearLayout teams, String name, int id, String score, boolean live) {
        LinearLayout line = row();
        line.setMinimumHeight(dp(27));
        addWeighted(line, teamMark(name, id, 19, 22));
        TextView points = label(score, 21, live ? LIVE : INK, true);
        points.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        points.setFontFeatureSettings("tnum");
        addFixed(line, points, 44);
        teams.addView(line);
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
        detailTab = "Timeline";
        details = null;
        pending = 1;
        header();
        renderDetails();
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
                if (loaded != null) selectedGame = MatchdayFeed.updatedGame(game, loaded);
                int position = scroll.getScrollY();
                boolean restoreFocus = scroll.hasFocus();
                renderDetails();
                if (inPlace) {
                    if (restoreFocus) scroll.requestFocus();
                    scroll.post(() -> scroll.scrollTo(0, position));
                }
            });
        }));
    }

    private void renderDetails() {
        resetContent();
        section(leagueName(selectedGame));
        MatchDetailPresentation presentation = MatchDetailPresentation.from(selectedGame.state,
                selectedGame.score, selectedGame.status, selectedGame.kickoffTbd);
        LinearLayout hero = row();
        hero.setGravity(Gravity.CENTER_VERTICAL);
        hero.setPadding(dp(18), dp(14), dp(18), dp(14));
        hero.setBackground(surface(SURFACE));
        addWeighted(hero, featuredTeam(selectedGame.home, selectedGame.homeId));
        LinearLayout result = column();
        result.setGravity(Gravity.CENTER);
        TextView scoreboard = centred(presentation.score, 32, INK);
        scoreboard.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        result.addView(scoreboard);
        TextView phase = centred(presentation.status, 16, presentation.live ? LIVE : MUTED);
        phase.setPadding(0, dp(3), 0, 0);
        result.addView(phase);
        result.setPadding(dp(8), 0, dp(8), 0);
        hero.addView(result, new LinearLayout.LayoutParams(dp(160), -2));
        addWeighted(hero, featuredTeam(selectedGame.away, selectedGame.awayId));
        addCard(content, hero);

        java.time.ZonedDateTime matchTime = Instant.ofEpochMilli(selectedGame.time)
                .atZone(java.time.ZoneId.systemDefault());
        note(selectedGame.kickoffTbd ? DAY.format(matchTime) : MATCH_DATE.format(matchTime));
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
            case "Lineups": lineups(); break;
            case "Stats": stats(); break;
            default: timeline(); break;
        }
        allowScrollFocus();
    }

    private void timeline() {
        JSONArray events = array(details, "keyEvents");
        section("Match timeline");
        boolean hasEvents = false;
        for (int i = 0; i < events.length(); i++) {
            JSONObject event = events.optJSONObject(i);
            if (event == null) continue;
            String type = child(event, "type").optString("type");
            if ("start-delay".equals(type) || "end-delay".equals(type)) continue;
            String description = event.optString("text", event.optString("shortText"));
            if (description.isEmpty()) continue;
            String time = child(event, "clock").optString("displayValue");
            dataRow(time.isEmpty() ? "•" : time, description);
            hasEvents = true;
        }
        if (!hasEvents) note("Match events have not been published.");
    }

    private void lineups() {
        JSONArray rosters = array(details, "rosters");
        if (rosters.length() == 0) { note("Lineups have not been published."); return; }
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
            side.addView(label(child(team, "team").optString("displayName"), 20, INK, true));
            side.addView(label(MatchdayFeed.object(team, "formation"), 15, ACCENT, true));
            JSONArray players = array(team, "roster");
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
                    side.addView(label(player.optString("jersey") + "   " + name, 16, INK, false));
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
        scoreRow(selectedGame.home, "Team stats", selectedGame.away);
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
        for (FootballConfig.Competition league : FootballConfig.competitions(prefs)) {
            if (FootballConfig.isCompetitionEnabled(prefs, league)) {
                sidebarAction("table:" + league.slug, league.name, "", league.slug.equals(tableLeague),
                        () -> showTable(league.slug));
            }
        }
        heading(tableLeague == null ? "League tables" : leagueName(tableLeague), "");
        if (pending > 0) { note("Loading table…"); return; }
        if (standings == null || standings.length() == 0) {
            note(tableLeague == null ? "Choose competitions in Settings." : "No table available for this competition.");
            return;
        }
        int before = content.getChildCount();
        for (int i = 0; i < standings.length(); i++) drawGroup(standings.optJSONObject(i));
        if (content.getChildCount() == before) note("No table available for this competition.");
        allowScrollFocus();
    }

    private void renderSettings() {
        resetContent();
        resetSidebar("Settings");
        sidebarAction("settings:teams", "Favourite teams", "", teamSettings, () -> settingGroup(true));
        sidebarAction("settings:leagues", "Competitions", "", !teamSettings, () -> settingGroup(false));
        SharedPreferences prefs = FootballConfig.preferences(this);
        if (teamSettings) {
            heading("Favourite teams", "These teams appear first on matchday and in Favourites.");
            int selected = FootballConfig.enabledTeams(prefs).size();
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
        heading("Competitions", "Choose which competitions appear in Matches and Tables.");
        int count = 0;
        Map<String, List<FootballConfig.Competition>> regions = new LinkedHashMap<>();
        for (FootballConfig.Competition competition : FootballConfig.competitions(prefs)) {
            if (FootballConfig.isCompetitionEnabled(prefs, competition)) count++;
            regions.computeIfAbsent(competition.region, key -> new ArrayList<>()).add(competition);
        }
        final int selected = count;
        for (Map.Entry<String, List<FootballConfig.Competition>> region : regions.entrySet()) {
            section(region.getKey());
            for (FootballConfig.Competition competition : region.getValue()) {
                boolean enabled = FootballConfig.isCompetitionEnabled(prefs, competition);
                String key = "competition_" + competition.slug;
                preferenceRow(key, competition.name, 0, enabled,
                        () -> togglePreference(key, enabled, selected, "Keep at least one competition."));
            }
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

    private void settingGroup(boolean teams) {
        if (teamSettings != teams) {
            teamSettings = teams;
            renderSettings();
        }
        focusSidebar(teams ? "settings:teams" : "settings:leagues");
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
        FootballConfig.preferences(this).edit().putBoolean(key, !enabled).apply();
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
        item.setFocusable(true);
        item.setOnClickListener(view -> action.run());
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
        tableRow("Pos", "Team", "Played", "GD", "Pts", false);
        for (int j = 0; j < entries.length(); j++) {
            JSONObject entry = entries.optJSONObject(j);
            if (entry == null) continue;
            JSONArray values = array(entry, "stats");
            JSONObject team = child(entry, "team");
            String name = team.optString("displayName");
            if (name.isEmpty()) continue;
            tableRow(statValue(values, "rank"), name, statValue(values, "gamesPlayed"),
                    statValue(values, "pointDifferential"), statValue(values, "points"),
                    favourites.contains(team.optInt("id")));
        }
    }

    private static String statValue(JSONArray values, String key) {
        for (int i = 0; i < values.length(); i++) {
            JSONObject value = values.optJSONObject(i);
            if (value != null && key.equals(value.optString("name"))) return value.optString("displayValue", "—");
        }
        return "—";
    }

    private void tableRow(String position, String name, String played, String gd, String points, boolean favourite) {
        LinearLayout row = cardRow();
        addFixed(row, label(position, 15, MUTED, false), 65);
        addWeighted(row, label(name, 17, favourite ? ACCENT : INK, true));
        for (String value : new String[]{played, gd, points}) addFixed(row, centred(value, 16, INK), 78);
        addCard(content, row);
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

    private void dataRow(String time, String title) {
        LinearLayout row = cardRow();
        addFixed(row, label(time, 15, ACCENT, true), 78);
        addWeighted(row, label(title, 16, INK, false));
        addCard(content, row);
    }

    private void resetContent() {
        scroll.setFocusable(false);
        content.removeAllViews();
        scroll.scrollTo(0, 0);
    }

    private void allowScrollFocus() {
        scroll.setFocusable(true);
        scroll.setBackground(focusSurface(Color.TRANSPARENT));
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
        button.setMinHeight(dp(40));
        button.setMinWidth(dp(40));
        button.setBackground(focusSurface(active ? SELECTED : Color.TRANSPARENT));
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
        LinearLayout team = column();
        team.setGravity(Gravity.CENTER);
        team.setPadding(dp(10), 0, dp(10), 0);
        team.addView(crestView(name, id), new LinearLayout.LayoutParams(dp(58), dp(58)));
        TextView title = centred(name, 21, INK);
        title.setPadding(0, dp(5), 0, 0);
        team.addView(title, new LinearLayout.LayoutParams(-1, -2));
        return team;
    }

    private View crestView(String name, int id) {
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
        loadCrest(id, crest);
        return holder;
    }

    private void loadCrest(int id, ImageView target) {
        if (id <= 0 || unavailableCrests.contains(id)) return;
        Bitmap cached = crests.get(id);
        if (cached != null) {
            displayCrest(target, cached);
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
            Bitmap loaded = TeamCrests.load(id);
            runOnUiThread(() -> {
                List<WeakReference<ImageView>> targets = crestRequests.remove(id);
                if (loaded == null) {
                    unavailableCrests.add(id);
                    return;
                }
                crests.put(id, loaded);
                for (WeakReference<ImageView> reference : targets) {
                    ImageView view = reference.get();
                    if (view != null) displayCrest(view, loaded);
                }
            });
        });
    }

    private void displayCrest(ImageView view, Bitmap crest) {
        GradientDrawable badge = surface(0xffe3eef9);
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

    private StateListDrawable focusSurface(int colour) {
        GradientDrawable focused = surface(colour == Color.TRANSPARENT ? colour : 0xff25473f);
        focused.setStroke(dp(2), 0xff9effd9);
        StateListDrawable states = new StateListDrawable();
        states.addState(new int[]{android.R.attr.state_focused}, focused);
        states.addState(new int[]{}, surface(colour));
        return states;
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
