#!/usr/bin/env bash
# Install + provision the Modem Agent from a PC with adb.
# Usage: scripts/install-adb.sh [path/to/app-debug.apk]
set -euo pipefail

ADB="${ADB:-adb}"
PKG="com.modemagent"
APK="${1:-app/build/outputs/apk/debug/app-debug.apk}"

if [ ! -f "$APK" ]; then
  echo "APK tidak ditemukan: $APK" >&2
  echo "Build dulu: ./scripts/build.sh :app:assembleDebug" >&2
  exit 1
fi

echo "== install =="
"$ADB" install -r "$APK"

echo "== permissions =="
for p in RECEIVE_SMS READ_PHONE_STATE CALL_PHONE WRITE_EXTERNAL_STORAGE WRITE_SECURE_SETTINGS; do
  "$ADB" shell pm grant "$PKG" "android.permission.$p" 2>/dev/null || echo "  (lewati $p)"
done

echo "== appop write_settings (for ConnectivityService.enforceTetherChangePermission) =="
"$ADB" shell appops set "$PKG" android:write_settings allow 2>/dev/null || echo "  (lewati appops)"

echo "== battery optimization whitelist =="
"$ADB" shell dumpsys deviceidle whitelist +"$PKG" 2>/dev/null || true

echo "== start service =="
"$ADB" shell am start-foreground-service -n "$PKG/.core.AgentService" 2>/dev/null || \
  "$ADB" shell am startservice -n "$PKG/.core.AgentService" || true

sleep 2
echo "== status =="
"$ADB" shell am broadcast -a com.modemagent.STATUS >/dev/null 2>&1 || true
sleep 1
"$ADB" shell cat /sdcard/ModemAgent/status.txt 2>/dev/null || echo "(status.txt belum ada; buka app lalu tekan Doctor Check)"

echo "== next =="
echo "Buka aplikasi 'Modem Agent' -> Doctor untuk self-test lengkap."
