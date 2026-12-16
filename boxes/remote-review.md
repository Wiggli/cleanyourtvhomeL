# Remote-first review

The Luqa source overlay builds on the synced fork. All checks listed below are source or build checks until repeated with the physical box and remote.

## Patterns used

- [Android TV Samples](https://github.com/android/tv-samples) and the [Android TV navigation guide](https://developer.android.com/design/ui/tv/guides/foundations/navigation-on-tv): make directional movement predictable and leave a clear route back to the screen that launched the task.

## Physical verification when the Luqa box is accessible

| Area | Verify on the actual TV |
|---|---|
| Home and Apps | Move in all four directions from the dock and Apps, including the last row; open an app and return to the same position. Confirm the original Home stays selected. |
| Luqa Gozo home | Check that captions do not cover the weather/football widgets and that the wallpapers still rotate. Open both add-ons and return to the same Home tile. |
| Luqa Weather and Football | Test city search, Back while searching, unavailable connection, retry, a delayed live match, midnight rollover in Malta time, and Back from match details with a partial feed failure. |
| Device controls and recovery | Verify HDMI/Go TV, volume, remote Home/Back, Wi‑Fi reconnect, and device sleep/wake. Check signing and rollback before any proposed installation. Do not change the updater or firmware during UI testing. |
