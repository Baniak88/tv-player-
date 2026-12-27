#!/usr/bin/env bash
set -euo pipefail
mkdir -p android-tv-smoke-output
cleanup() {
  if [[ -n "${rotation_server_pid:-}" ]]; then kill "$rotation_server_pid" 2>/dev/null || true; fi
  adb logcat -d -v brief -s AndroidRuntime TestRunner > android-tv-smoke-output/runtime.txt
  for name in series-star-off series-star-on android-options-portrait android-options-landscape android-bouquets-portrait android-bouquet-selected android-touch-failure android-firestick-home android-firestick-movies android-firestick-series android-firestick-film android-firestick-serial android-firestick-tv android-home-portrait android-movies-portrait android-series-portrait android-series-landscape android-tv-portrait android-tv-landscape android-player-tv-portrait android-player-tv-landscape android-film-portrait android-film-landscape android-serial-portrait android-serial-landscape android-player-film-portrait; do
    adb exec-out run-as pl.tvplayer.preview cat "files/$name.png" > "android-tv-smoke-output/$name.png" || true
  done
}
trap cleanup EXIT
adb shell settings put secure immersive_mode_confirmations confirmed
# The published package replaces the previous release in place, starts, stays alive and cannot be debugged.
curl --silent --show-error --fail --location --output previous.apk https://github.com/Baniak88/tv-player-/releases/download/v2.3.0-android/OKTV-Player-Android-2.3.0.apk
echo 'ee70054df004eb7f7da1643339c85144ba8aaf97aaab3774627d44aa7491c448  previous.apk' | sha256sum -c -
adb install previous.apk
adb shell input keyevent KEYCODE_WAKEUP
adb shell wm dismiss-keyguard
adb shell am start -W -n pl.tvplayer.preview/pl.tvplayer.TvActivity
adb install -r apk/release/android-release.apk
adb logcat -c
adb shell am start -W -n pl.tvplayer.preview/pl.tvplayer.TvActivity
sleep 8
adb shell pidof pl.tvplayer.preview
adb shell dumpsys package pl.tvplayer.preview > android-tv-smoke-output/release-package.txt
grep -q 'versionName=2.4.0' android-tv-smoke-output/release-package.txt
if grep -E '^ *(pkgFlags|flags)=.*DEBUGGABLE' android-tv-smoke-output/release-package.txt; then echo 'The published package is debuggable'; exit 1; fi
if adb logcat -d -s AndroidRuntime:E | grep 'FATAL EXCEPTION'; then exit 1; fi
adb shell dumpsys window > android-tv-smoke-output/release-window.txt
grep -E 'mCurrentFocus|mFocusedApp|mWakefulness|mAwake' android-tv-smoke-output/release-window.txt || true
adb exec-out screencap -p > android-tv-smoke-output/android-release-start.png
adb shell uiautomator dump /sdcard/release.xml
adb shell cat /sdcard/release.xml > android-tv-smoke-output/release-ui.xml
grep -o 'text="[^"]\+"' android-tv-smoke-output/release-ui.xml | head -20
grep -q 'package="pl.tvplayer.preview"' android-tv-smoke-output/release-ui.xml
echo 'ANDROID_RELEASE_UPGRADE=passed'
adb uninstall pl.tvplayer.preview
adb install apk/debug/android-debug.apk
adb shell am start -W -n pl.tvplayer.preview/pl.tvplayer.TvActivity
adb install -r apk/debug/android-debug.apk
adb install apk/androidTest/debug/android-debug-androidTest.apk
adb shell am force-stop pl.tvplayer.preview
adb shell input keyevent KEYCODE_WAKEUP
adb shell wm dismiss-keyguard
adb shell am instrument -w -r -e class pl.tvplayer.PlaybackRecoveryTest,pl.tvplayer.AndroidLiveVideoRecoveryTest,pl.tvplayer.AndroidPlaybackDiagnosticsTest,pl.tvplayer.PlaybackBandwidthTest,pl.tvplayer.StreamResumptionTest pl.tvplayer.preview.test/androidx.test.runner.AndroidJUnitRunner | tee android-tv-smoke-output/playback.txt
grep -q 'OK (19 tests)' android-tv-smoke-output/playback.txt
adb shell am force-stop pl.tvplayer.preview
# Configure the phone before its process starts, so the first touch test is not
# observing an Activity being recreated during a density change.
adb shell wm size 400x800
adb shell wm density 160
# FULL_SENSOR must rotate with accelerometer input even when Android's auto-rotate is off.
adb shell wm user-rotation lock 0
adb shell settings put system accelerometer_rotation 0
python3 scripts/android-rotation-server.py > android-tv-smoke-output/rotation-host.txt 2>&1 &
rotation_server_pid=$!
for attempt in {1..50}; do
  if curl --silent --fail http://127.0.0.1:8769/health >/dev/null; then break; fi
  sleep 0.1
done
curl --silent --fail http://127.0.0.1:8769/health >/dev/null
adb shell am instrument -w -r -e class pl.tvplayer.AndroidResponsiveTest pl.tvplayer.preview.test/androidx.test.runner.AndroidJUnitRunner | tee android-tv-smoke-output/touch.txt
grep -q 'OK (13 tests)' android-tv-smoke-output/touch.txt
test "$(adb shell settings get system accelerometer_rotation | tr -d '\r')" = 0
echo 'ANDROID_SENSOR_ROTATION_WITH_SYSTEM_LOCK=passed'
adb shell am force-stop pl.tvplayer.preview
adb shell am instrument -w -r -e class pl.tvplayer.AndroidMovieHttpTest pl.tvplayer.preview.test/androidx.test.runner.AndroidJUnitRunner | tee android-tv-smoke-output/http.txt
grep -q 'OK (13 tests)' android-tv-smoke-output/http.txt
adb shell am force-stop pl.tvplayer.preview
adb shell am instrument -w -r -e class pl.tvplayer.EpisodeNavigationTest pl.tvplayer.preview.test/androidx.test.runner.AndroidJUnitRunner | tee android-tv-smoke-output/episodes.txt
grep -q 'OK (2 tests)' android-tv-smoke-output/episodes.txt
echo 'ANDROID_RESPONSIVE_CHECKS_PASSED=47'
