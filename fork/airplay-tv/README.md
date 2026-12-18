# AirPlay TV for the family Gozo dock

The Luqa receiver uses a separate package, `com.wiggli.airplay`, so the original receiver and its preferences can be retained. Use one receiver at a time because they share port 7000. From Control Centre on the same local network, open Screen Mirroring and choose **Living Room TV**. Version 1.1 displays an automatically rotating black phone with a perspective camera, raised lenses and a live receiver label. Pause spin saves the motion preference. The animation stops when the view is hidden. How to use shows the current resolution, frame rate limit and PIN setting. Its label does not identify a connected sender.

The default H.264 profile advertises 1080p at 30 fps. Settings can change these limits. Restart refreshes the network advertisements. Browsing the receiver no longer launches a player. Streaming, pairing and audio can open it. A disconnect clears stale mirroring state and the fullscreen player waits for pairing to finish.

## Building the receiver

Use a JDK 17 toolchain with Android SDK 37.0, build tools 36, Bash, git, unzip, curl and shasum. Run `bash fork/airplay-tv/build.sh` from the repository. The script uses a new temporary directory and prints the unsigned APK path. Keep the signing key outside the repository and reuse it for upgrades.

The patch modifies [Android AirPlay Server v0.0.36](https://github.com/jqssun/android-airplay-server/tree/a46cca0a6a1274e9e33c0e750f0f1c1eb1d881ea) under the accompanying GPLv3 license. The build reuses the unmodified ARMv7 native libraries from that exact verified upstream release. Its native sources, pinned submodules and build scripts are in [the upstream native tree](https://github.com/jqssun/android-airplay-server/tree/a46cca0a6a1274e9e33c0e750f0f1c1eb1d881ea/app/src/main/cpp). This build targets the 32-bit GO box. No receiver APK, key or TV configuration is included here.
