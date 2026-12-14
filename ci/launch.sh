#!/usr/bin/env bash
# بيتشغّل جوه خطوة المحاكي في CI بعد ما الأندرويد يقلع.
set -x

mkdir -p ci-out
adb shell getprop ro.build.version.sdk || true
adb shell input keyevent 82 || true

PKG=eg.masaad.app.debug
APK=""
for f in $(ls app/build/outputs/apk/debug/*.apk 2>/dev/null); do
  echo "trying $f"
  if adb install -r -t "$f"; then APK="$f"; break; fi
done
if [ -z "$APK" ]; then echo "NO_APK_INSTALLED"; exit 1; fi
echo "INSTALLED=$APK"

adb shell monkey -p "$PKG" -c android.intent.category.LAUNCHER 1 || true
sleep 25

adb exec-out screencap -p > ci-out/screenshot.png
adb logcat -d > ci-out/logcat.txt || true
adb shell dumpsys activity activities > ci-out/activities.txt || true

PID=$(adb shell pidof "$PKG" | tr -d '\r')
echo "PID=$PID"
if [ -z "$PID" ]; then
  echo "APP_NOT_RUNNING"
  grep -n -A 40 -E "FATAL EXCEPTION|AndroidRuntime" ci-out/logcat.txt || true
  exit 1
fi
echo "APP_RUNNING_OK"
