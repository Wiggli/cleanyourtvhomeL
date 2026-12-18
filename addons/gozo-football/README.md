# Gozo Football

An Android TV match centre built for the Luqa parents' box and its `family-gozo` theme. Manchester United, AC Milan, England and Italy are selected initially, while the television settings screen allows each team and competition to be enabled or hidden without changing the launcher itself.

Installing this add-on is optional and it should only be installed on the Luqa Gozo-themed TV if the football experience is wanted there. Other TVs and themes are unaffected.

## What it shows

- Matches opens on the current local day, shows live games first, then followed teams and the remaining fixtures. Choose a league and use All, Live, Upcoming or Results to narrow the list. League counts follow the active filter.
- In Matches, press Down from All competitions to reach European Cups or your starred shortcuts. Select a competition and choose Add to favourites to pin it. Off entries can be enabled with OK. Empty dates show the next available matchday from the current and following three calendar months when ESPN lists fixtures.
- Press OK on a fixture for its venue, league positions, recent results and previous meetings where available. Each recent result shows the featured club’s goals first. Previous meetings use home team first.
- Live and finished matches open the timeline. Press OK on an event for the commentary. Overview, Lineups and Stats share the same scoreboard. Before kick-off, Stats shows season figures. Back returns to the selected match.
- Favourites shows upcoming fixtures and recent results for all followed teams or for a single team. Choose **Add a team** to search ESPN's clubs and national teams.
- Tables shows standings with club crests. Select a club to see its record, including goals scored and conceded where available.
- Settings groups followed teams and competitions in the same interface. Changes are saved immediately. The Gozo Home widget still shows the next selected fixture.

The app queries ESPN's public, undocumented football feeds and team crest CDN. Today's scores refresh once a minute while the match list is open and a fixture is live or about to start. Lineups, events, stats and tables depend on competition and match coverage. The ESPN interfaces can change without notice.

No ads, analytics, telemetry, accounts or background service are included.

## Permissions

- `INTERNET` - fetches football data from `site.api.espn.com` and team crests from `a.espncdn.com`.
- `com.wiggli.gozofootball.READ_INTERESTS` - signature permission that limits the read-only Home widget feed to the matching launcher signer.

There are no other runtime permissions.

## Build

Use the same JDK 17 and Android SDK 34 setup as the launcher:

```sh
cd addons/gozo-football
./gradlew assembleRelease
```

Install the resulting APK only on the Luqa Gozo-themed TV. Once installed, Home discovers the `Football` module card and asks once whether it should be shown. The Home match panel reads only the selected team names, public ESPN identifiers and enabled competitions; settings remain writable only inside the football app.

## Data configuration

The four initial team choices are:

- Manchester United - ESPN team ID `360`
- AC Milan - ESPN team ID `103`
- England - ESPN team ID `448`
- Italy - ESPN team ID `162`

All four teams are shown on first use. Follow or unfollow teams under Favourites or Settings. Matches and Tables show enabled competitions, including the major European leagues, Maltese Premier League, UEFA competitions and international football. A newly followed club can add its default league to the list. Search results may include teams for which ESPN publishes only partial or no match data. At least one team and one competition always remain selected.

## Tested on

The add-on targets Android API 34 and runs on the Luqa Amino GO Amigo7xGM with Android 12.
