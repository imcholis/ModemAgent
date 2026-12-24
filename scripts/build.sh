#!/usr/bin/env bash
# Build helper: resolves a working JDK / Android SDK on this machine, then runs ./gradlew.
# Usage: scripts/build.sh [gradle args...]   (default: :app:testDebugUnitTest :app:assembleDebug)
set -euo pipefail
cd "$(dirname "$0")/.."

if [ -z "${JAVA_HOME:-}" ] || [ ! -x "$JAVA_HOME/bin/java" ]; then
  for c in \
    "$HOME/.zcode/preinstalled-tools/jdk-21.0.13.1+2" \
    "/c/Users/mnurc/.zcode/preinstalled-tools/jdk-21.0.13.1+2"; do
    if [ -x "$c/bin/java" ]; then export JAVA_HOME="$c"; break; fi
  done
fi

if [ -z "${ANDROID_HOME:-}" ]; then
  for d in "$HOME/Android/Sdk" "/c/Users/mnurc/Android/Sdk"; do
    if [ -d "$d/platforms" ]; then export ANDROID_HOME="$d"; break; fi
  done
fi

if [ "$#" -eq 0 ]; then
  set -- :app:testDebugUnitTest :app:assembleDebug
fi
exec bash ./gradlew "$@"
