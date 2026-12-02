#!/usr/bin/env bash
set -euo pipefail

# Live end-to-end check of an unmodified optimized APK. Requires a signed-out,
# Korean emulator fixture whose onboarding is complete; changes its playback queue.
apk_path="${1:?Usage: run.sh APK [emulator-5554] [ALL|LISTS_ONLY|OFF]}"
probe_serial="${2:-emulator-5554}"
probe_source="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
probe_output="$probe_source/../../build/android-release-probe"
probe_sdk="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-$HOME/Library/Android/sdk}}"
probe_tools="$probe_sdk/build-tools/37.0.0"
probe_android="$probe_sdk/platforms/android-37/android.jar"
probe_java="${JAVA_HOME:?Set JAVA_HOME to JDK 21}/bin/javac"
probe_adb="$probe_sdk/platform-tools/adb"
probe_key="${LAYA_PROBE_KEYSTORE:-$HOME/.android/debug.keystore}"

mkdir -p "$probe_output/classes" "$probe_output/dex"
"$probe_java" --release 17 -classpath "$probe_android" -d "$probe_output/classes" "$probe_source/ReleaseSmoke.java"
"$probe_tools/d8" --lib "$probe_android" --output "$probe_output/dex" "$probe_output/classes/com/music/laya/releaseprobe/ReleaseSmoke.class"
"$probe_tools/aapt2" link -I "$probe_android" --manifest "$probe_source/AndroidManifest.xml" -o "$probe_output/probe.apk"
python3 - "$probe_output" <<'PY'
from pathlib import Path
from zipfile import ZipFile
import sys
output = Path(sys.argv[1])
with ZipFile(output / 'probe.apk', 'a') as apk:
    apk.write(output / 'dex/classes.dex', 'classes.dex')
PY
# Only the independent probe uses the standard Android test key. The APK under
# test is installed exactly as supplied and never repackaged or re-signed.
"$probe_tools/apksigner" sign --ks "$probe_key" --ks-pass pass:android --key-pass pass:android "$probe_output/probe.apk"
"$probe_adb" -s "$probe_serial" install --no-incremental -r "$apk_path"
"$probe_adb" -s "$probe_serial" install --no-incremental -r "$probe_output/probe.apk"
trap '"$probe_adb" -s "$probe_serial" uninstall com.music.laya.releaseprobe >/dev/null 2>&1 || true' EXIT
"$probe_adb" -s "$probe_serial" shell am force-stop com.music.laya
"$probe_adb" -s "$probe_serial" shell am instrument -w -e expectedProxyScope "${3:-}" com.music.laya.releaseprobe/.ReleaseSmoke | tee "$probe_output/results.txt"
grep -q 'RELEASE SMOKE PASSED' "$probe_output/results.txt"
