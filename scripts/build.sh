#!/usr/bin/env bash
# Build helper: resolves JDK / Android SDK then runs ./gradlew.
# Usage: scripts/build.sh [gradle args...]   (default: :app:testDebugUnitTest :app:assembleDebug)
set -euo pipefail
cd "$(dirname "$0")/.."

java_bin() {
  local home="$1"
  if command -v cygpath >/dev/null 2>&1; then
    home="$(cygpath -u "$home")"
  fi
  printf '%s/bin/java' "$home"
}

if [ -z "${JAVA_HOME:-}" ] || [ ! -x "$(java_bin "$JAVA_HOME")" ]; then
  if command -v java >/dev/null 2>&1; then
    export JAVA_HOME="$(dirname "$(dirname "$(readlink -f "$(command -v java)")")")"
  fi
fi
if [ -z "${ANDROID_HOME:-}" ]; then
  for d in "${ANDROID_SDK_ROOT:-}" "$HOME/Android/Sdk" "$HOME/Library/Android/sdk" "/usr/local/lib/android/sdk"; do
    if [ -n "$d" ] && [ -d "$d/platforms" ]; then export ANDROID_HOME="$d"; break; fi
  done
fi
if [ -z "${JAVA_HOME:-}" ] || [ ! -x "$(java_bin "$JAVA_HOME")" ]; then
  echo "JAVA_HOME tidak ditemukan. Set JAVA_HOME ke JDK 17+ atau tambahkan java ke PATH." >&2
  exit 1
fi
if [ -z "${ANDROID_HOME:-}" ] || [ ! -d "$ANDROID_HOME/platforms" ]; then
  echo "Android SDK tidak ditemukan. Set ANDROID_HOME ke folder SDK." >&2
  exit 1
fi
if [ "$#" -eq 0 ]; then
  set -- :app:testDebugUnitTest :app:assembleDebug
fi
exec bash ./gradlew "$@"
