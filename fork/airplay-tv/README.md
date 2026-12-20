# AirPlay TV for the family Gozo dock

The Luqa receiver uses a separate package, `com.wiggli.airplay`, so the original receiver and its preferences can be retained. Use one receiver at a time because they share port 7000. From Control Centre on the same local network, open Screen Mirroring and choose **Living Room TV**. The waiting screen in 1.4 displays two rotating phones in black and burgundy in front of an open midnight laptop. This shared illustration works for every sender without a device selector. The phone displays show the receiver name. Pause spin saves the motion preference and the animation stops while hidden. How to use includes iPhone and Mac instructions, the resolution, frame rate limit and PIN setting.

During fullscreen mirroring, press OK or a direction on the remote to show the controls over the picture. Back toggles the menu and returns from Settings. Hide menu dismisses it immediately. Mini player appears on devices that support picture in picture. Settings contains Logs, Restart and Stop. Restart and Stop both require confirmation.

To check the menu, let it fade after five seconds, press OK once, then use Right to move focus and Back to dismiss. The video surface should remain the same size and the decoder should stay running. Check that opening Settings and pressing Back returns to the picture. With automatic fullscreen disabled, Full screen remains available from the preview.

The default H.264 profile advertises 1080p at 30 fps. Settings can change these limits. Restart refreshes the network advertisements. Browsing the receiver no longer launches a player. Streaming, pairing and audio can open it. A disconnect clears stale mirroring state and the fullscreen player waits for pairing to finish.

## Mirroring in 1.2

The renderer keeps a compatible AVC decoder open when the sender rotates within the negotiated 1080p bounds. It drains pending output even when the phone stops sending frames, then stops polling. Display attachment uses the current texture transform and a new session discards the previous image. Standalone audio requires an audio stream instead of being inferred from the end of mirroring.

To check the renderer on a GO box, alternate 24-frame H.264 sequences at 498×1080 and 1920×1080 twice, with a pause after each sequence. Verify all 96 outputs and the visible crop after each transition. Delay attaching the display until after the first frame to check the static-screen case. A separate live test should switch between screen mirroring and video playback, then stop and reconnect.

## Building the receiver

Use a JDK 17 toolchain with Android SDK 37.0, build tools 36, Bash, git, unzip, curl and shasum. Run `bash fork/airplay-tv/build.sh` from the repository. The script uses a new temporary directory and prints the unsigned APK path. Keep the signing key outside the repository and reuse it for upgrades.

The patch modifies [Android AirPlay Server v0.0.36](https://github.com/jqssun/android-airplay-server/tree/a46cca0a6a1274e9e33c0e750f0f1c1eb1d881ea) under the accompanying GPLv3 license. The build reuses the unmodified ARMv7 native libraries from that exact verified upstream release. Its native sources, pinned submodules and build scripts are in [the upstream native tree](https://github.com/jqssun/android-airplay-server/tree/a46cca0a6a1274e9e33c0e750f0f1c1eb1d881ea/app/src/main/cpp). This build targets the 32-bit GO box. No receiver APK, key or TV configuration is included here.
