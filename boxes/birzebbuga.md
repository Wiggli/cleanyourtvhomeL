# Birżebbuġa box

This is the box in Birżebbuġa. It is one of the three tracked boxes.

No device-specific theme or configuration has been confirmed in this fork, so this profile intentionally contains no guessed settings.

## Stremio movie shelf pilot

This box is the target for the [separate Stremio source patch](patches/birzebbuga-stremio-pilot.patch). The older [draft PR #4](https://github.com/Wiggli/cleanyourtvhomeL/pull/4) is not the build for this box. The patch is carried forward by the shared upstream sync, not applied to the Luqa release.

Build only after the patch passes the [apply check](README.md#keeping-the-two-box-builds-aligned-with-upstream). In the patched worktree's `launcher/` directory run `./gradlew -PlauncherApplicationId=com.gathin.tvhome.birzpilot testDebugUnitTest lintDebug assembleDebug`. The prototype has a different package and does not declare itself as a Home replacement. It remains off until `content_rows` is set to `true` in the pilot's config. Box support and real-remote operation have not been verified. No update channel has been set up.

The pilot preserves the Apps route on Home and remembers a movie card per shelf category as titles move or drop out. Real-remote verification is tracked in the [remote-first review](remote-review.md).
