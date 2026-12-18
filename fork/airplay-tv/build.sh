#!/usr/bin/env bash
set -euo pipefail
: "${ANDROID_HOME:?Set ANDROID_HOME to an Android SDK with platform 37 and build tools 36}"
here=$(cd "$(dirname "$0")" && pwd)
build=$(mktemp -d)
echo "Build directory $build"
cd "$build"
git clone --branch v0.0.36 --depth 1 https://github.com/jqssun/android-airplay-server.git receiver
cd receiver
test "$(git rev-parse HEAD)" = a46cca0a6a1274e9e33c0e750f0f1c1eb1d881ea
git apply "$here/receiver.patch"
curl -fLsS https://github.com/jqssun/android-airplay-server/releases/download/v0.0.36/app-release.apk -o ../upstream.apk
echo 'b8c7c595ed93f91562feedce92c27800f08f9c84df424f6ac2045e82324cf2a4  ../upstream.apk' | shasum -a 256 -c -
abi=armeabi-v7a
mkdir -p app/src/main/jniLibs/$abi
for lib in airplay_native crypto oboe c++_shared; do
    unzip -j ../upstream.apk "lib/$abi/lib$lib.so" -d app/src/main/jniLibs/$abi
done
bash gradlew --max-workers=4 assembleRelease
echo "Sign $PWD/app/build/outputs/apk/release/app-release-unsigned.apk with apksigner before installing."
