#!/usr/bin/env bash
# Verification gate for Modem Agent (ecc:verification-loop style):
#   unit/Robolectric tests + assembleDebug + lintDebug  -> PASS/FAIL summary
# Usage: scripts/verify.sh
set -uo pipefail
cd "$(dirname "$0")/.."

LOG="${TMPDIR:-/tmp}/modemagent-verify.log"
./scripts/build.sh :app:testDebugUnitTest :app:assembleDebug :app:lintDebug >"$LOG" 2>&1
rc=$?

if command -v python3 >/dev/null 2>&1; then PYTHON_BIN=python3; else PYTHON_BIN=python; fi
"$PYTHON_BIN" -I - "$rc" "$LOG" <<'PY'
import glob, os, re, sys
rc = int(sys.argv[1]); log_path = sys.argv[2]
tot = fail = 0
for p in glob.glob("app/build/test-results/testDebugUnitTest/*.xml"):
    s = open(p, encoding="utf-8", errors="ignore").read()
    m = re.search(r'tests="(\d+)" skipped="(\d+)" failures="(\d+)" errors="(\d+)"', s)
    if m:
        tot += int(m.group(1)); fail += int(m.group(3)) + int(m.group(4))
lint_err = lint_warn = 0
lp = "app/build/reports/lint-results-debug.txt"
if os.path.exists(lp):
    t = open(lp, encoding="utf-8", errors="ignore").read()
    lint_err = t.count(" Error: "); lint_warn = t.count(" Warning: ")
apk = "app/build/outputs/apk/debug/app-debug.apk"
apk_ok = os.path.exists(apk)
ok = rc == 0 and fail == 0 and lint_err == 0 and tot > 0 and apk_ok
print("=== VERIFY %s ===" % ("PASS" if ok else "FAIL"))
print("gradle_rc=%d tests=%d failed=%d lint_errors=%d lint_warnings=%d apk=%s" % (
    rc, tot, fail, lint_err, lint_warn,
    ("%d bytes" % os.path.getsize(apk)) if apk_ok else "MISSING"))
if not ok:
    print("--- relevant log lines ---")
    try:
        lines = open(log_path, encoding="utf-8", errors="ignore").read().splitlines()
        hits = [x for x in lines if "FAILED" in x or x.startswith("e: ") or " Error:" in x]
        for l in hits[-20:]:
            print(l[:240])
    except Exception:
        pass
sys.exit(0 if ok else 1)
PY
