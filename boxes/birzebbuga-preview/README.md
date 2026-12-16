# Birżebbuġa side-by-side preview

This is a neutral profile for the Birżebbuġa branch. Install the preview as an ordinary TV app on test hardware, without changing its default Home, firmware, app permissions, or update channel. Never use the production Luqa package ID. Private device preferences are not in this example.

From `launcher/`:

```sh
./gradlew -PlauncherApplicationId=com.gathin.tvhome.birzpilot \
  -PpreviewVersionCode=21 testDebugUnitTest assembleDebug
```

Open **Birżebbuġa Preview** once to create its own files directory. Use this example only in the preview package's config, not the existing launcher's config. Keep any existing preview preferences when merging. On-device smoke test: Home still returns to the original launcher; Settings offers **Show Stremio movies** only when Android permission is needed; Down from the dock enters the Stremio shelf when it has movies, Down reaches a title, and Up returns to the dock. **Apps** remains a separate button. Check both populated and empty states. The selected title should open in Stremio.

The shelf reads movie, series, season and episode entries published to Android TV by the installed Stremio app, in the order it publishes. It prefers the published poster, with the published thumbnail as fallback, including canonical public Stremio MetaHub catalogue artwork, with no redirects, account information or tracking parameters. If art cannot be read, it keeps a readable title. The preview does not fetch arbitrary add-on URLs or autoplay trailers.

Design references: [Android TV JetStream sample](https://github.com/android/tv-samples/tree/main/JetStreamCompose), [DpadRecyclerView focus memory](https://github.com/rubensousa/DpadRecyclerView/blob/master/docs/selection.md), and [Android TV preview program fields](https://developer.android.com/reference/android/media/tv/TvContract.PreviewPrograms).
